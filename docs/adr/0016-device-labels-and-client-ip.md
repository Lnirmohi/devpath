# ADR-0016: Device labels and client IP

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

The active-devices screen shows a label per session, and rate limits and security events need the client IP.

## Decision

- Device labels come from simple hand-written User-Agent parsing (browser and OS). They are cosmetic only. No library.
- Client IP: never trust the left side of `X-Forwarded-For`, because clients can spoof it. Take the entry appended by Render's proxy (the rightmost).

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Hand-written parsing (chosen) / UA library | No dependency | Coarse labels |
| Rightmost `X-Forwarded-For` (chosen) / leftmost | Not spoofable by the client | Wrong if more proxies are added in front |

## Consequences

- Render's docs do not state its client-IP header. This MUST be verified on the live demo before the IP limits (ADR-0015) rely on it.
- Adding a CDN or second proxy later changes which entry is correct.
- The User-Agent is client-supplied, so labels must never drive security decisions.
