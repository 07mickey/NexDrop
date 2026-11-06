# API Contract

This document specifies the proposed RESTful API endpoints, request/response formats, and HTTP status codes for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Status: `[PROPOSED]`**  
> All endpoints, payloads, and error codes are proposed specifications for the MVP implementation, adhering to OpenAPI 3.0 standards.

---

## 1. Conventions

- **Base URL**: `/api/v1`
- **Content-Type**: `application/json` (except photo upload endpoints which accept `multipart/form-data`)
- **Authentication**: Bearer JWT (`Authorization: Bearer <token>`)
- **Date/Time Standard**: ISO-8601 (`YYYY-MM-DD` or `YYYY-MM-DDTHH:mm:ssZ`)
- **Error Response**: RFC 7807 Problem Details representation:
  ```json
  {
    "type": "https://nexdrop.internal/errors/slot-capacity-exceeded",
    "title": "Slot Capacity Exceeded",
    "status": 409,
    "detail": "The requested delivery slot has reached its maximum capacity.",
    "timestamp": "2026-11-06T14:30:00Z"
  }
  ```

---

## 2. Endpoints

### 2.1 Register Expected Parcel
Allows a resident to pre-register an upcoming delivery.

- **Method**: `POST`
- **Path**: `/api/v1/parcels/expected`
- **Access**: `ROLE_RESIDENT`
- **Request Body**:
  ```json
  {
    "trackingNumber": "AWB98231023",
    "courierPartner": "Amazon",
    "vendorName": "Cloudtail",
    "deliveryRestriction": "STANDARD",
    "expectedArrivalDate": "2026-11-07",
    "notes": "Fragile kitchenware"
  }
  ```
- **Response `201 Created`**:
  ```json
  {
    "id": 101,
    "trackingNumber": "AWB98231023",
    "courierPartner": "Amazon",
    "deliveryRestriction": "STANDARD",
    "status": "EXPECTED",
    "createdAt": "2026-11-06T14:30:00Z"
  }
  ```
- **Errors**:
  - `400 Bad Request`: Validation failure (missing tracking number, invalid restriction enum).

---

### 2.2 Delegate Courier OTP
Allows a resident to securely delegate an incoming courier delivery OTP.

- **Method**: `POST`
- **Path**: `/api/v1/parcels/{id}/delegate-courier-otp`
- **Access**: `ROLE_RESIDENT`
- **Request Body**:
  ```json
  {
    "courierOtp": "849201"
  }
  ```
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "otpDelegated": true,
    "message": "Courier OTP encrypted and securely stored for one-time reception access."
  }
  ```
- **Errors**:
  - `400 Bad Request`: Delivery restriction is `OPEN_BOX` or `CUSTOMER_ONLY` (delegation disallowed).
  - `404 Not Found`: Parcel not found or not owned by requesting resident.

---

### 2.3 Access Delegated Courier OTP
Allows reception staff to view a delegated courier OTP exactly once.

- **Method**: `GET`
- **Path**: `/api/v1/parcels/{id}/courier-otp`
- **Access**: `ROLE_RECEPTION`
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "courierOtp": "849201",
    "courierPartner": "Amazon",
    "accessedAt": "2026-11-06T15:10:00Z",
    "warning": "Viewing OTP is NOT proof of delivery. Confirm physical parcel receipt separately."
  }
  ```
- **Errors**:
  - `404 Not Found`: No delegated OTP found for this parcel.
  - `409 Conflict`: OTP has already been accessed (one-time access policy violation).

---

### 2.4 Reception Physical Parcel Intake
Records physical arrival of a package, condition assessment, and photo upload.

- **Method**: `POST`
- **Path**: `/api/v1/parcels/intake`
- **Access**: `ROLE_RECEPTION`
- **Content-Type**: `multipart/form-data`
- **Request Parts**:
  - `trackingNumber`: "AWB98231023"
  - `conditionStatus`: "INTACT" (or `TORN`, `CRUSHED`, `TAMPERED`, `LEAKING`)
  - `holdingLocation`: "RACK-2-BIN-B"
  - `photo`: Binary image file (JPEG / PNG)
  - `notes`: Optional string
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "trackingNumber": "AWB98231023",
    "status": "RECEIVED_AT_RECEPTION",
    "conditionStatus": "INTACT",
    "holdingLocation": "RACK-2-BIN-B",
    "photoUrl": "/api/v1/parcels/101/photo",
    "intakeTimestamp": "2026-11-06T15:12:00Z"
  }
  ```

---

### 2.5 Browse Available Delivery Slots
Allows a resident to check available delivery windows with open capacity.

- **Method**: `GET`
- **Path**: `/api/v1/delivery-slots/available`
- **Access**: `ROLE_RESIDENT`
- **Query Parameters**:
  - `date`: `YYYY-MM-DD`
- **Response `200 OK`**:
  ```json
  [
    {
      "slotId": 12,
      "slotDate": "2026-11-06",
      "startTime": "18:30:00",
      "endTime": "19:30:00",
      "capacityLimit": 20,
      "bookedCount": 7,
      "remainingCapacity": 13
    }
  ]
  ```

---

### 2.6 Schedule Delivery Slot
Reserves a doorstep delivery slot for one or more received parcels.

- **Method**: `POST`
- **Path**: `/api/v1/parcels/{id}/schedule-delivery`
- **Access**: `ROLE_RESIDENT`
- **Request Body**:
  ```json
  {
    "slotId": 12
  }
  ```
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "status": "SCHEDULED_FOR_DELIVERY",
    "slotId": 12,
    "scheduledWindow": "2026-11-06 18:30 - 19:30"
  }
  ```
- **Errors**:
  - `409 Conflict`: Slot has reached maximum capacity.
  - `400 Bad Request`: Parcel is not currently in `RECEIVED_AT_RECEPTION` status.

---

### 2.7 Verify Doorstep Handover OTP
Completed by apartment delivery runner at the resident's doorstep.

- **Method**: `POST`
- **Path**: `/api/v1/parcels/{id}/complete-handover`
- **Access**: `ROLE_RUNNER`
- **Request Body**:
  ```json
  {
    "handoverOtp": "5928"
  }
  ```
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "status": "DELIVERED_TO_DOORSTEP",
    "handoverTimestamp": "2026-11-06T19:05:00Z",
    "deliveredByRunnerId": 8
  }
  ```
- **Errors**:
  - `400 Bad Request`: Invalid handover OTP code.
  - `404 Not Found`: Parcel not found or not in active delivery run.

---

### 2.8 Get Parcel Custody History
Retrieves full audit log and state changes for a parcel.

- **Method**: `GET`
- **Path**: `/api/v1/parcels/{id}/history`
- **Access**: `ROLE_RESIDENT`, `ROLE_ADMIN`, `ROLE_RECEPTION`
- **Response `200 OK`**:
  ```json
  {
    "parcelId": 101,
    "trackingNumber": "AWB98231023",
    "history": [
      {
        "eventType": "EXPECTED_REGISTERED",
        "actorRole": "RESIDENT",
        "timestamp": "2026-11-06T10:00:00Z",
        "notes": "Expected from Amazon"
      },
      {
        "eventType": "COURIER_OTP_ACCESSED",
        "actorRole": "RECEPTION",
        "timestamp": "2026-11-06T15:10:00Z",
        "notes": "Accessed by Staff ID 3"
      },
      {
        "eventType": "PARCEL_RECEIVED",
        "actorRole": "RECEPTION",
        "timestamp": "2026-11-06T15:12:00Z",
        "notes": "Condition INTACT, placed in RACK-2-BIN-B"
      },
      {
        "eventType": "DELIVERED",
        "actorRole": "RUNNER",
        "timestamp": "2026-11-06T19:05:00Z",
        "notes": "Handover OTP verified at doorstep"
      }
    ]
  }
  ```
