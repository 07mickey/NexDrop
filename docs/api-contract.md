# API Contract

This document specifies the proposed RESTful API endpoints, request/response formats, and error codes for the NexDrop service.

> [!IMPORTANT]
> **Status: `[PROPOSED]`**  
> All endpoints, parameters, and payloads are proposed specifications for the initial MVP implementation and subject to revision during active development.

---

## 1. Conventions

- **Base URL**: `/api/v1`
- **Content-Type**: `application/json` (unless uploading multipart binaries)
- **Standard Date Format**: ISO-8601 (`YYYY-MM-DDTHH:mm:ssZ`)
- **Error Format**: RFC 7807 Problem Details representation:
  ```json
  {
    "type": "https://nexdrop.internal/errors/drop-expired",
    "title": "Drop Expired",
    "status": 410,
    "detail": "The requested drop has expired and is no longer available.",
    "timestamp": "2026-11-06T14:30:00Z"
  }
  ```

---

## 2. Endpoints

### 2.1 Create a Drop
Uploads one or more files and creates a new drop container.

- **Method**: `POST`
- **Path**: `/api/v1/drops`
- **Content-Type**: `multipart/form-data`
- **Request Form Parts**:
  - `files`: One or more binary files (`MultipartFile[]`).
  - `title` (optional): Short text description (max 120 chars).
  - `ttlMinutes` (optional): Lifespan in minutes (default: 1440 [24h], min: 10, max: 10080 [7 days]).
  - `maxDownloads` (optional): Integer threshold for auto-expiry.
  - `passcode` (optional): Secret passcode string required to unlock files.

- **Response `201 Created`**:
  ```json
  {
    "id": "e3b0c442-98fc-1c14-9afb-4c72fe016832",
    "title": "Quarterly Reports",
    "accessToken": "a8f7c9e2b104938a4c01",
    "managementKey": "mk_7b4c9e1208fa",
    "shareUrl": "https://nexdrop.internal/d/e3b0c442-98fc-1c14-9afb-4c72fe016832?token=a8f7c9e2b104938a4c01",
    "expiresAt": "2026-11-07T14:30:00Z",
    "maxDownloads": 5,
    "passcodeRequired": true,
    "files": [
      {
        "id": "550e8400-e29b-41d4-a716-446655440000",
        "fileName": "q3_report.pdf",
        "fileSizeBytes": 1048576,
        "contentType": "application/pdf"
      }
    ]
  }
  ```

---

### 2.2 Get Drop Metadata
Retrieves drop details, file list, and expiration status before downloading.

- **Method**: `GET`
- **Path**: `/api/v1/drops/{id}`
- **Query Parameters**:
  - `token` (required): High-entropy access token matching the drop.
- **Headers**:
  - `X-Drop-Passcode` (optional): Required if the drop is passcode-protected.

- **Response `200 OK`**:
  ```json
  {
    "id": "e3b0c442-98fc-1c14-9afb-4c72fe016832",
    "title": "Quarterly Reports",
    "expiresAt": "2026-11-07T14:30:00Z",
    "downloadCount": 1,
    "maxDownloads": 5,
    "passcodeRequired": true,
    "isUnlocked": true,
    "files": [
      {
        "id": "550e8400-e29b-41d4-a716-446655440000",
        "fileName": "q3_report.pdf",
        "fileSizeBytes": 1048576,
        "contentType": "application/pdf"
      }
    ]
  }
  ```

- **Error Responses**:
  - `401 Unauthorized`: Passcode missing or invalid.
  - `403 Forbidden`: Token invalid.
  - `404 Not Found`: Drop ID does not exist.
  - `410 Gone`: Drop has reached expiration timestamp or download limit.

---

### 2.3 Download a File
Streams binary content for a specific file within an active drop.

- **Method**: `GET`
- **Path**: `/api/v1/drops/{id}/files/{fileId}`
- **Query Parameters**:
  - `token` (required): High-entropy access token.
- **Headers**:
  - `X-Drop-Passcode` (optional): Required if the drop is passcode-protected.

- **Response `200 OK`**:
  - **Headers**:
    - `Content-Disposition: attachment; filename="q3_report.pdf"`
    - `Content-Type: application/pdf`
    - `Content-Length: 1048576`
    - `X-Content-Type-Options: nosniff`
  - **Body**: Binary byte stream.

- **Error Responses**:
  - `401 Unauthorized`: Passcode missing or incorrect.
  - `404 Not Found`: Drop or file not found.
  - `410 Gone`: Drop expired or maximum download limit reached.

---

### 2.4 Revoke Drop
Allows the sender to immediately terminate and delete a drop.

- **Method**: `DELETE`
- **Path**: `/api/v1/drops/{id}`
- **Headers**:
  - `X-Management-Key` (required): Secret key returned during drop creation.

- **Response `204 No Content`**: Drop successfully revoked.
- **Error Responses**:
  - `401 Unauthorized`: Management key is missing or invalid.
  - `404 Not Found`: Drop not found.

