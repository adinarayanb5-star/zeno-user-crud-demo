# Zeno User CRUD Demo

A **demo only**, not a production service. This small Java 21 application provides user CRUD and includes one
intentional runtime defect for Zeno to fix. Users are stored in a real, file-backed H2 SQL database and persist
across restarts. It has no authentication and listens only on localhost; do not use real personal data.

## Run and test

Install Java 21+ and Maven, then run:

```powershell
mvn test
mvn compile
$h2 = "$env:USERPROFILE\.m2\repository\com\h2database\h2\2.4.240\h2-2.4.240.jar"
java -cp "target\classes;$h2" com.example.demo.UserServer
```

In another PowerShell terminal:

```powershell
curl.exe -i -X POST http://127.0.0.1:8081/users -d "name=Anita&email=anita%40example.com"
curl.exe -i http://127.0.0.1:8081/users
curl.exe -i http://127.0.0.1:8081/users/1
curl.exe -i -X PATCH http://127.0.0.1:8081/users/1 -d "name=Anita+Rao&email=anita%40example.com"
curl.exe -i -X DELETE http://127.0.0.1:8081/users/1
```

The API uses `application/x-www-form-urlencoded` request bodies and plain-text responses. Creating a user requires
`name` and `email`; unknown IDs return 404. The database is `data/users.mv.db`, relative to the working directory.
The default H2 credentials (`sa` with a blank password) are for this local demo only. A custom port and H2 JDBC URL
can be supplied as the first and second program arguments. Tests use separate temporary database files.

## Jira ticket to create

**Summary:** Partial user update fails when email is omitted

**Steps:** Create a user with a name and email, then send:

```powershell
curl.exe -i -X PATCH http://127.0.0.1:8081/users/1 -d "name=Anita+Rao"
```

**Actual:** HTTP 500 because an absent email causes a `NullPointerException`.

**Expected / acceptance criteria:**
- A name-only update returns 200, changes the name and preserves the existing email.
- An email-only update preserves the existing name; an explicitly blank value is rejected with 400.
- Unknown user IDs return 404 and existing create, read, full update and delete behavior still works.
- Enable or replace the disabled regression test and ensure `mvn test` passes.

The regression test is intentionally disabled so the starting repository has a passing baseline for Zeno's sandbox.
The normal CRUD test covers updates containing both fields and does not exercise the defect.

## Try it with Zeno

1. Create the Jira ticket above in an authorized Jira project and note its actual key.
2. Grant your tenant access to this GitHub repository and that Jira project, then register the repository in Zeno.
3. Configure GitHub/Jira credentials, an AI provider and Zeno's Docker sandbox. Start an AI Developer change
   request with role `BUG_FIX`, the project ID, your Jira issue key and tests enabled.
4. Follow the workflow job and review the resulting pull request. Zeno does not merge it.

Zeno runs Maven offline. Its default runner does not pre-cache H2, so first build a demo-specific runner using the
network for dependency downloads:

```powershell
# First build Zeno's base image as described in Zeno's README, then run in this demo's folder:
docker build -f Dockerfile.zeno -t zeno-demo-runner:1 .
```

Set `ZENO_TEST_RUNNER_IMAGE=zeno-demo-runner:1` in the Zeno backend environment and restart the backend. The test
container still uses Zeno's sandbox settings and an isolated network; H2 runs inside the test process and requires
no database server or mock. Building this image does not modify Zeno's default runner.
