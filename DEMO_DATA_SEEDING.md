# Reusable demo data

The backend exposes one super-admin-only endpoint that creates a realistic, connected demo world and uploads bundled profile and pet pictures to the configured S3 bucket.

## What it creates

- 40 verified users and 80 pets
- 40 profile pictures and 80 pet pictures
- follows, blocks, chats, and 250 encrypted messages
- pending, accepted, rejected, and cancelled partner requests
- active and ended matches
- activities, reactions, and notifications
- unmatched compatible pets so the partner feed works immediately

## Run it

1. Add a shared password for the demo users to the normal untracked `.env`:

```text
DEMO_DATA_PASSWORD=DemoPass123
```

It must contain at least eight characters. Your normal database, Redis, AWS, SendGrid, JWT, and super-admin variables must also be configured.

2. Start the application normally:

```powershell
docker compose up -d --build
docker compose logs -f fauna
```

3. Log in as the configured super admin:

```http
POST /api/admin/login
Content-Type: application/json

{
  "username": "<SUPER_ADMIN_USERNAME>",
  "password": "<SUPER_ADMIN_PASSWORD>"
}
```

Copy `tokenDTO.accessToken` from the response.

4. Seed the data:

```http
POST /api/demo/seed
Authorization: Bearer <access-token>
```

The endpoint has no request body. Anonymous users, normal users, and regular admins cannot call it.

Example response:

```json
{
  "dataSkipped": false,
  "profilePicturesAdded": 40,
  "petPicturesAdded": 80,
  "counts": {
    "users": 40,
    "pets": 80,
    "messages": 250
  }
}
```

Calling the endpoint again is safe. Core data is skipped after completion, and only missing pictures are uploaded. If an image upload fails, fix the S3 configuration and call the same endpoint again.

## Demo login

- Email: `ahmed.hassan@demo.petzania.invalid`
- Username: `ahmedhassan`
- Password: the value of `DEMO_DATA_PASSWORD`

All 40 demo accounts use that password. Their names, usernames, emails, bios, pets, and pictures are fixed and unique. The `.invalid` email domain cannot deliver mail to real people.

Useful accounts:

- `ahmedhassan`: populated community, chats, notifications, and partner-feed candidates
- `karimmostafa` / `farahemad`: pending cat partner request
- `mahmoudamr` / `reemsherif`: active cat match
- `noahanderson` / `avathompson`: ended dog match
- `raniasaeed`: has blocked `marwanosama`

## Important

- The endpoint is always available but requires `SUPER_ADMIN`.
- Do not call it in production: all demo accounts share one password.
- Repeated calls do not reset changes made to existing demo records.
- To rebuild the core dataset, use an empty database. Never remove a staging or production database volume accidentally.
- Tests mock S3 and email and never use real provider credentials.
