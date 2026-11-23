# Git & GitHub Team Workflow Guide

This document defines the official Git and GitHub development workflow for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Audience & Context:**  
> This guide is tailored for a **two-member beginner-friendly academic engineering team**. It establishes clean, reproducible, and safe version-control practices designed around our core engineering priorities:
> 1. **Correctness**
> 2. **Security**
> 3. **Maintainability**
> 4. **Performance**
> 5. **Scalability**

---

## A. Repository Information

| Attribute | Details |
| :--- | :--- |
| **Project Name** | **NexDrop** |
| **Official Repository URL** | `https://github.com/07mickey/NexDrop.git` |
| **Project Purpose** | Smart apartment parcel reception, courier OTP delegation, and scheduled doorstep delivery coordination. |
| **Team Size** | 2 Collaborators |
| **Default Branch** | `main` |
| **Role of `main`** | Serves as the single source of truth for **stable, verified, and passing** project code. Direct unreviewed pushes to `main` are strictly prohibited. |

---

## B. Git Fundamentals for Beginners

Understanding the difference between your local machine and GitHub is the foundation of reliable version control.

### 1. Local Git vs. GitHub
- **Git (Local)**: The command-line version-control engine running on your laptop. It records changes in a hidden `.git` folder on your disk. You can commit and create branches entirely offline.
- **GitHub (Remote)**: A cloud-hosted platform that hosts a shared copy of your Git repository. It enables code sharing, peer code reviews through Pull Requests, issue tracking, and automated testing.

### 2. Core Concepts Glossary

```
+------------------+         git add         +------------------+        git commit        +------------------+
|                  | ──────────────────────> |                  | ───────────────────────> |                  |
| Working Directory|                         |   Staging Area   |                          | Local Repository |
| (Your code files)| <────────────────────── |  (Index buffer)  |                          |   (Git history)  |
+------------------+       git restore       +------------------+                          +------------------+
                                                                                                    │
                                                                   git push / git pull              │
                                                                                                    ▼
                                                                                           +------------------+
                                                                                           | GitHub (Remote)  |
                                                                                           | (Cloud origin)   |
                                                                                           +------------------+
```

| Term | Simple Definition | Practical NexDrop Example |
| :--- | :--- | :--- |
| **Repository (Repo)** | The project directory containing all source files and the full historical record of changes in `.git`. | The `Java Project` workspace folder. |
| **Working Directory** | The actual files you see and edit in your IDE (VS Code, IntelliJ, etc.). | Modifying `NexDropApplication.java`. |
| **Staging Area (Index)** | The holding buffer where you place specific modified files before sealing them into a commit. | Staging only `pom.xml` using `git add pom.xml`. |
| **Commit** | A permanent, cryptographically hashed snapshot of staged changes accompanied by an explanatory message. | Commit `9718ba1` with message `docs(phase-2): finalize C7...`. |
| **Branch** | An independent pointer to a line of development, allowing you to work on a feature without breaking `main`. | `feature/parcel-registration`. |
| **Remote** | A pointer to the cloud-hosted repository on GitHub (usually named `origin`). | `origin` $\rightarrow$ `https://github.com/07mickey/NexDrop.git`. |
| **Fetch** | Downloading remote commit metadata without merging or changing your local files. | `git fetch origin`. |
| **Pull** | Fetching remote changes and immediately integrating them into your current local branch. | `git pull --ff-only origin main`. |
| **Push** | Uploading your local commits to the remote repository on GitHub. | `git push -u origin feature/delivery-booking`. |
| **Merge** | Combining the commit history of two branches together. | Integrating an approved feature branch into `main`. |
| **Pull Request (PR)** | A formal proposal on GitHub to merge changes from one branch into another, reviewed and verified by your teammate. | A request to merge `feature/auth` into `main`. |
| **Merge Conflict** | An event where Git cannot automatically combine two commits because the same line in the same file was modified differently on both sides. | Both team members edited line 15 of `application.yml`. |

---

## C. Branch Strategy

To keep development simple, transparent, and manageable for a two-person team, NexDrop adopts a lightweight **Feature-Branch Workflow** instead of complex GitFlow structures.

```
       (Feature Branch: feature/parcel-intake)
               o───o───o
              /         \  (Pull Request & Code Review)
main ────────o───────────o───────────────────────────────────►
```

### 1. Branch Categories

| Branch Prefix | Purpose | Naming Format | Concrete Examples |
| :--- | :--- | :--- | :--- |
| `main` | Production-ready, verified codebase. | `main` | `main` |
| `feature/` | New functional business features. | `feature/<short-kebab-name>` | `feature/user-authentication`<br>`feature/parcel-management`<br>`feature/delivery-booking` |
| `fix/` | Bug fixes or correction patches. | `fix/<short-kebab-name>` | `fix/booking-capacity`<br>`fix/security-filter-order` |
| `docs/` | Documentation-only updates or ADRs. | `docs/<short-kebab-name>` | `docs/github-workflow`<br>`docs/api-contract-update` |

### 2. Branch Lifecycle Rules
1. **Never commit directly to `main`**: All work must be conducted in an isolated branch.
2. **Branch from up-to-date `main`**: Always ensure your local `main` is synchronized before creating a new branch.
3. **Short-Lived Branches**: Keep branches small and focused on a single task (1–3 days maximum). Merge promptly once tests and code review pass.
4. **Delete upon Merge**: Once a Pull Request is merged into `main` on GitHub, delete the feature branch both remotely and locally.

---

## D. Commit Message Conventions

NexDrop uses a standardized, beginner-friendly version of **Conventional Commits**. Consistent commit messages make git logs readable and help trace when features or regressions were introduced.

### 1. Standard Format
```
<type>(<scope>): <concise description in imperative mood>
```

### 2. Approved Commit Types

| Type | When to Use | Good Example |
| :--- | :--- | :--- |
| `feat` | Adding a new feature or endpoint. | `feat(parcel): add parcel registration endpoint` |
| `fix` | Correcting a bug, calculation error, or security flaw. | `fix(booking): prevent duplicate slot capacity reduction` |
| `docs` | Modifying or adding documentation files in `docs/` or `README.md`. | `docs(github): add team Git workflow` |
| `test` | Adding, updating, or fixing automated tests without changing production code. | `test(auth): add login validation tests` |
| `refactor` | Code restructuring without altering external functionality. | `refactor(delegation): extract OTP decryption to helper bean` |
| `build` | Changes to `pom.xml`, build plugins, or dependencies. | `build(maven): add flyway-mysql dependency` |
| `chore` | Routine housekeeping, `.gitignore` updates, or config adjustments. | `chore(git): update gitignore for local uploads` |

### 3. Commit Content Rules
- **Imperative Mood**: Write "add feature", not "added feature" or "adds feature".
- **Truthful Descriptions**: Never state "all tests pass" in a commit message unless tests were empirically executed.
- **Atomic Commits**: Each commit should represent one logical change. Do not bundle unrelated refactoring with feature code.

---

## E. Daily Development Workflow (12-Step Protocol)

Follow these exact twelve steps whenever starting or completing a coding task:

```
 Step 1: git status / git branch  ──►  Step 2: Sync main  ──►  Step 3: Create Branch
                │                                                          │
                ▼                                                          ▼
 Step 6: git push branch          ◄──  Step 5: Test & Commit  ◄──  Step 4: Write Code
                │
                ▼
 Step 7: Open PR on GitHub        ──►  Step 8: Peer Review ──►  Step 9: Merge to main
```

1. **Check Current State**: Run `git branch` and `git status` to make sure you know where you are.
2. **Switch to `main`**: `git switch main`
3. **Synchronize with GitHub**: `git fetch origin` followed by `git pull --ff-only origin main`.
4. **Create a Feature Branch**: `git switch -c feature/<your-feature-name>`
5. **Implement Small Logical Change**: Write clean, commented code adhering to [`coding-standards.md`](coding-standards.md).
6. **Execute Relevant Tests**: Run `./mvnw test` to verify your changes do not break existing functionality.
7. **Inspect Diff**: Review your exact changes using `git diff`. Ensure no debug code, logs, or secrets were left behind.
8. **Stage Intended Files**: Stage only the specific files modified for this task using `git add <file-path>`.
9. **Commit**: Record your change with an expressive message: `git commit -m "feat(scope): concise summary"`.
10. **Push Feature Branch**: Publish your branch to GitHub: `git push -u origin feature/<your-feature-name>`.
11. **Open a Pull Request**: On GitHub, open a PR targeting `main` with a detailed summary and test evidence.
12. **Review, Verify, and Merge**: Your teammate reviews the code, automated checks pass, and the PR is merged into `main`.

---

## F. Safe Git Commands Reference

All commands must be executed from the **project root directory** (`/Users/manojv/Desktop/Java Project`).

| Command | Purpose | When to Use |
| :--- | :--- | :--- |
| `git status` | Displays working tree status, staged files, modified files, and untracked files. | Run constantly before staging, committing, or switching branches. |
| `git branch` | Lists local branches; highlights the currently active branch with `*`. | When checking which branch you are on. |
| `git branch -a` | Lists all local and remote tracking branches. | When looking for a branch your teammate pushed to GitHub. |
| `git switch main` | Switches your working tree to the local `main` branch. | Before pulling latest changes or cutting a new feature branch. |
| `git switch -c <name>` | Creates a new branch and immediately switches to it. | When beginning a new task. |
| `git fetch origin` | Downloads new branches and commit history from GitHub without altering local files. | To safely see what your teammate has pushed. |
| `git pull --ff-only origin main` | Updates your local `main` branch with remote changes only if it can fast-forward cleanly. | Daily synchronization of `main`. |
| `git diff` | Shows unstaged character and line differences in your working directory. | Before staging files to review what you changed. |
| `git diff --staged` | Shows line differences between staged files and the last commit. | Right before running `git commit`. |
| `git add <file>` | Adds a specific file to the staging area. | Always prefer staging specific files over staging everything blindly. |
| `git commit -m "msg"` | Creates a permanent snapshot of staged changes with a commit message. | When a self-contained unit of work is verified. |
| `git push -u origin <branch>` | Uploads your branch to GitHub and sets upstream tracking. | When pushing a feature branch for the first time. |
| `git log --oneline -10` | Shows the 10 most recent commits in compact single-line format. | To verify recent commit history. |
| `git remote -v` | Displays configured remote repository names and URLs. | To verify where your repository pushes and fetches. |
| `git merge <branch>` | Integrates commits from the specified branch into your active branch. | When incorporating updates into your working branch. |

---

## G. Pull Request (PR) Workflow

Even in a two-person team, Pull Requests are essential. They eliminate "surprise" bugs, ensure cross-training, and provide an audit record of technical decisions.

### 1. Author Responsibilities
When opening a PR on GitHub, fill out the description template:
- **Problem Statement**: What bug does this fix or what feature does this add?
- **Key Changes**: Bulleted list of files and classes created or modified.
- **Verification Evidence**: Proof that `./mvnw test` or manual Postman requests passed (include command output or status codes).
- **Documentation**: Confirm that relevant files in `docs/` have been updated in lockstep.

### 2. Reviewer Checklist
The reviewing teammate must inspect the PR before approval:
- [ ] **Correctness**: Does the logic accurately satisfy the business requirements?
- [ ] **Core Invariant**: Does any code violate the rule that courier OTP viewing is **never** proof of delivery?
- [ ] **Security**: Are credentials, `.env` files, or secrets exposed? Are inputs validated?
- [ ] **Testing**: Are edge cases and error conditions tested?
- [ ] **Coding Standards**: Does code adhere to [`coding-standards.md`](coding-standards.md)?

### 3. Merging
- Once approved and verified, merge using GitHub's **"Squash and merge"** or **"Create a merge commit"** (as agreed by the team).
- Delete the remote feature branch on GitHub.

---

## H. Merge Conflict Handling

A merge conflict occurs when two team members edit the same line of code or when one member deletes a file that another modified. **Conflicts are normal in collaborative programming; do not panic.**

### 1. Step-by-Step Resolution Protocol

#### Step 1: Identify Conflicted Files
Run `git status`. Conflicted files appear under `Unmerged paths`:
```bash
git status
# Example: both modified: src/main/resources/application.yml
```

#### Step 2: Open Conflicted Files in Your IDE
Git inserts conflict markers into the file:
```text
<<<<<<< HEAD (Your current branch changes)
server.port: 8080
=======
server.port: 8081
>>>>>>> feature/new-port (Incoming branch changes)
```

#### Step 3: Communicate with Teammate
- **Mandatory Rule**: **Never guess or blindly accept "ours" or "theirs".**
- Call or message your teammate: *"We both modified the server port in application.yml. Which value should we standardize on?"*

#### Step 4: Manually Edit the Code
Remove the markers (`<<<<<<<`, `=======`, `>>>>>>>`) and keep the correct combined code:
```yaml
server.port: 8080
```

#### Step 5: Test and Finalize
Run tests to verify that resolution did not introduce syntax errors:
```bash
./mvnw test
git add src/main/resources/application.yml
git commit -m "fix(merge): resolve application.yml port conflict"
```

---

## I. Twelve Mandatory Git Safety Rules

These rules are non-negotiable across the team:

1. **NEVER use `git reset --hard`** without explicit team consultation. It permanently destroys uncommitted changes.
2. **NEVER force-push to `main` (`git push -f origin main`)**. Force-pushing overwrites teammate history.
3. **NEVER use `git push --force` as a routine workaround**. Use `--force-with-lease` only on your personal feature branch if rebase was required.
4. **NEVER delete another member's branch** on GitHub without their verbal or written confirmation.
5. **NEVER discard uncommitted work** with `git restore .` without reviewing unstaged changes.
6. **NEVER overwrite existing documentation** without reading and understanding its current contents.
7. **NEVER use `git add .` blindly**. Always use `git status` and stage specific files (`git add <file>`) to avoid committing temporary scratch files.
8. **NEVER commit secrets**: Passwords, API keys, JWT tokens, `.env` files, or private keys must never enter Git history.
9. **NEVER rewrite shared Git history** (e.g., interactive rebase on commits already pushed to a shared branch).
10. **NEVER pull or merge blindly** when your working tree contains uncommitted changes. Stash or commit first.
11. **NEVER use `git clean -fd`** without running `git clean -nd` (dry-run) first to see what will be permanently deleted.
12. **NEVER claim synchronization succeeded** without checking `git status` and `git log`.

---

## J. Security & `.gitignore` Protocol

### 1. What Must NEVER Be Committed
The following files and patterns are strictly blocked from version control:
- `.env` and `.env.local` (Local database passwords, secret keys).
- Compiled artifacts (`target/`, `*.class`, `*.jar`).
- IDE configuration folders (`.idea/`, `.vscode/`, `*.iml`).
- OS metadata (`.DS_Store`, `Thumbs.db`).
- Runtime binary uploads (`uploads/parcel-photos/*`).
- Local MySQL database files or dumps (`*.sql`, `*.dump`).

### 2. `.env` vs. `.env.example`
- **`.env`**: Contains your **actual local development secrets** (e.g. `MYSQL_ROOT_PASSWORD=...`). It is strictly ignored by `.gitignore` (line 59) and must stay exclusively on your local machine.
- **`.env.example`**: A committed public template showing collaborators which environment variables are required, using **placeholder values only** (e.g., `MYSQL_ROOT_PASSWORD=change_this_root_password_locally`).

---

## K. Two-Member Collaboration Rules

To ensure smooth pair development:

1. **Daily Sync Before Coding**: At the start of each work session, message your teammate:
   - *"I am working on feature/delivery-slot-capacity today."*
   - *"Are you touching database-design.md or pom.xml?"*
2. **File Division**: Avoid editing the same Java class or documentation file simultaneously whenever possible. Divide work by layers or domain packages:
   - *Member A*: Implements `ParcelIntakeController` and `ParcelIntakeService`.
   - *Member B*: Implements `DeliverySlotController` and `DeliverySlotService`.
3. **Keep Commits Small & Granular**: Push small, logical commits daily rather than a massive 50-file commit once a week.
4. **Communicate Blockers Early**: If a merge conflict or dependency failure occurs, pause and resolve it together rather than hacking around it.

---

## L. Recovery & Troubleshooting Recipes

| Scenario | Symptom | Safe Recovery Command Sequence |
| :--- | :--- | :--- |
| **Local branch behind remote** | `git push` rejected with "Updates were rejected because the remote contains work". | `git fetch origin`<br>`git merge origin/main` (or `git pull --ff-only origin main` on `main`) |
| **Local branch ahead of remote** | `git status` reports "Your branch is ahead of 'origin/main' by 2 commits". | Verify commits: `git log origin/main..HEAD`<br>If ready to share: `git push origin <branch>` |
| **Accidental Staging** | You ran `git add .` and staged `.env` or temporary files. | Unstage safely: `git restore --staged .env`<br>Or unstage all: `git restore --staged .` (leaves files modified in working tree) |
| **Accidental Commit** | Committed before running tests or forgot a file (commit not pushed yet). | Undo commit, keep changes staged: `git reset --soft HEAD~1` |
| **Uncommitted changes blocking pull** | `git pull` reports "error: Your local changes would be overwritten by merge". | Check status: `git status`<br>Stash changes: `git stash push -m "work-in-progress"`<br>Pull: `git pull --ff-only origin main`<br>Restore changes: `git stash pop` |
| **Authentication Failure** | `Permission to 07mickey/NexDrop.git denied to user`. | Verify remote: `git remote -v`<br>Use a GitHub Personal Access Token (PAT) with `repo` scope, or configure SSH keys (`git remote set-url origin git@github.com:07mickey/NexDrop.git`). |

> [!CAUTION]
> **Destructive Recovery Warning:**  
> Commands such as `git reset --hard`, `git push --force`, or `git clean -fd` can cause permanent data loss. **Never execute these commands without consulting your teammate first.**

---

## M. Antigravity AI Operating Instructions

When developing with the Antigravity AI assistant, the agent must strictly adhere to the following version-control operating protocol:

### 1. Before Any Git Operation
1. Execute `git status` to inspect current working-tree cleanliness.
2. Confirm the active branch using `git branch --show-current`.
3. Review recent history using `git log -3 --oneline`.
4. Inspect pending differences using `git diff` or `git diff --staged`.
5. Verify whether uncommitted changes belong to the active user prompt.
6. **Preserve unrelated teammate or user changes untouched.**

### 2. Before Creating Commits
1. Review staged and unstaged files to ensure zero stray or temporary files are included.
2. Confirm that `.env`, tokens, passwords, and secrets are **not** present in the diff.
3. Verify that relevant automated tests (`./mvnw test`) pass.
4. Confirm the commit message follows Conventional Commits format (`type(scope): message`).
5. **Never automatically commit unless the user explicitly requested a commit.**

### 3. Before Pushing to Remote
1. Confirm the destination remote URL using `git remote -v`.
2. Confirm the destination branch matches the active feature branch.
3. Fetch remote updates (`git fetch origin`) and check for divergence.
4. If local and remote histories are unrelated or diverged, **stop immediately and report the discrepancy to the user**.
5. **Never execute `git push --force` or overwrite remote work.**

