## Part 2 | A five-minute interview demo

Use a private local development database. The first launch creates the administrator using the email and password in .env only if no admin exists. Keep this file out of Git and screenshots. Changing ADMIN_PASSWORD later does not reset a stored password. Use the same .env and database if upgrading from Part 1. If upgrading from Part 1, add the missing JWT and admin settings listed in .env.example before starting.

In another PowerShell terminal, from the pulseops folder, try this once with the server running.

```powershell
$api = "http://127.0.0.1:8080/api"
$credentials = @{email="viewer-$([guid]::NewGuid())@example.test";password=[guid]::NewGuid().ToString("N")}
$signup = $credentials.Clone()
$signup.name = "Demo"
$signup.role = "ADMIN"
$viewer = Invoke-RestMethod "$api/auth/register" -Method Post -ContentType application/json -Body ($signup | ConvertTo-Json)
$viewer
$login = Invoke-RestMethod "$api/auth/login" -Method Post -ContentType application/json -Body ($credentials | ConvertTo-Json)
$headers = @{Authorization="Bearer $($login.token)"}
Invoke-RestMethod "$api/auth/me" -Headers $headers
Invoke-RestMethod "$api/users" -Headers $headers
```

The viewer stays VIEWER despite requesting ADMIN. The final request should fail with 403. Log in as the seeded admin to promote that viewer. Use this only with the generated local .env.

```powershell
$config = Get-Content .env -Raw | ConvertFrom-StringData
$adminBody = @{email=$config.ADMIN_EMAIL;password=$config.ADMIN_PASSWORD} | ConvertTo-Json
$session = Invoke-RestMethod "$api/auth/login" -Method Post -ContentType application/json -Body $adminBody
$adminHeaders = @{Authorization="Bearer $($session.token)"}
Invoke-RestMethod "$api/users?page=0&size=10" -Headers $adminHeaders
Invoke-RestMethod "$api/users/$($viewer.id)/role" -Method Patch -Headers $adminHeaders -ContentType application/json -Body (@{role="DEVELOPER"} | ConvertTo-Json)
```

Run the viewer login and /me commands again to see DEVELOPER. Old tokens retain their original permissions until expiration, including after a demotion. This avoids a role lookup on every protected request. A production system needing immediate revocation could check a token version in the database.

### Follow one login in the debugger

1. AccountController.login accepts an email and password. @Valid checks the request against the rules in dto/Accounts.java. A DTO is a small object carrying only the fields meant for an API.
2. AccountService.login normalizes the email and calls LoginAttempts.check. Redis stores timestamps of failures. After five failures in the last minute, the next request gets 429. Counting and recording are separate operations, so simultaneous requests may exceed the limit. This is a local teaching implementation.
3. UserRepository.findByEmail fetches a user. BCrypt compares the supplied password with the saved hash. Invalid credentials return the same 401 message for known and unknown emails. BCrypt limits inputs to 72 UTF-8 bytes.
4. On success the server signs a JWT carrying the user ID, role and expiry. Its contents can be read, so never put passwords in a token. SecurityConfig checks the signature and time before protected requests reach the controller.
5. ApiErrors formats errors. A 401 means the caller needs valid credentials. A 403 means the authenticated caller lacks permission. Validation errors return 400 and duplicate email returns 409.

### Questions to practise aloud

- How do you prevent a user from signing up as ADMIN? Registration accepts only name, email and password. The entity starts as VIEWER.
- Why use BCrypt? Each stored hash includes a salt. Matching verifies a password without storing its plaintext.
- Where does the session live? The client holds the signed token. The server checks it on each request.

