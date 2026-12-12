# ADR-0024: Resend verification by signing up again

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

[ADR-0018](0018-session-lifetime-csrf-and-login-rules.md) left a dedicated "resend verification email" path undecided. The server already sends a fresh verification link when an unverified address signs up again, limited to one email of a kind per account every 5 minutes.

## Decision

No dedicated resend button or endpoint for now. A person who did not get the email signs up again with the same address. The "Check your email" screen tells them to check spam, or wait 5 minutes and sign up again.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Repeat sign-up (chosen) | No new endpoint or screen; reveals nothing about which emails exist | Less obvious; the person must re-enter the password |
| Dedicated resend endpoint and button | Clear to the user | New contract, throttling rules, and a screen; needs care not to reveal which emails exist |

## Consequences

- A repeat sign-up does not change the stored account: the new password is discarded. The screen text says to sign up again "with the same details" so nobody thinks a password was changed.
- The 5-minute window is counted from the last request, not from delivery, so a delayed email may still block an early retry.
- A repeat sign-up inside the 5-minute window sends nothing and looks identical, so the screen text carries the 5-minute hint.
- A dedicated resend can be added later without changing sign-up.
