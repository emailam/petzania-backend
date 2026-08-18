# Deployment Notes

## Trusted client IP forwarding

Public authentication rate limiting currently identifies clients using the request's direct IP address.

Before deploying behind a reverse proxy or load balancer, configure trusted client-IP forwarding. Otherwise, the backend may see the proxy's IP for every user, causing all users to share one rate-limit bucket.

Only trust forwarded-IP headers from a known proxy. Never trust `X-Forwarded-For` directly from any client because it can be spoofed.
