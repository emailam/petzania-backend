# Cloud issues

- Pet picture/vaccine URL lists can shift if an id is missing (`resolveUrls` drops gaps; use `resolveUrlMap`).
- `validateUpload` reads 16 bytes then `putObject` reads the stream again — a non-resettable stream can upload a truncated file.
