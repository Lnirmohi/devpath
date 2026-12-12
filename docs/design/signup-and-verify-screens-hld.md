# Sign-up and Email Verification Screens: High-Level Design

- **Covers:** the first two frontend screens of Slice 1: `/sign-up` and `/verify-email`.
- **Status:** design, written before the code. Nothing here is built yet. The backend endpoints it uses are merged (`register`, `verify-email`).
- **Companion:** [`signup-and-verify-screens-lld.md`](signup-and-verify-screens-lld.md) (files, states, tests).
- **Backend context:** [`foundations-and-signup-hld.md`](foundations-and-signup-hld.md) explains what the server does. This document does not repeat it.

## 1. Summary

A new visitor needs to create an account and confirm their email address. Two screens do that.

1. **Sign-up.** The person enters an email and a password. Whatever the server knows about the account, the screen answers the same way: "Check your email." This is deliberate. It stops anyone using the form to find out which addresses already have an account.
2. **Email verification.** The email contains a link to our website. The page reads the one-time code from the link, sends it to the server, and shows one of two results: confirmed, or "This link is invalid or has expired."

Three ideas shape the design.

1. **One answer for every sign-up.** The screen never says "this email is taken".
2. **The link does not use the code until the page asks.** The page, not the link, sends the code. Email scanners that open links therefore cannot use it up ([ADR-0014](../adr/0014-identity-endpoints.md)).
3. **Clear help before sending.** The form checks length and format first so most mistakes are explained instantly, and the server's own messages are shown next to the right field when it disagrees.

## 2. Analogies

| Idea | Analogy |
| --- | --- |
| Same answer for every sign-up | A club receptionist who says "we'll send you a letter" to everyone, member or not. |
| Verification page sends the code | A ticket that only works when you hand it to the gate, not when someone merely picks it up. |
| Code removed from the address bar | Tearing the stub off the ticket after use, so it is not left lying around in browser history. |

## 3. What the person sees

```mermaid
flowchart LR
    A[Sign-up form] -->|valid and sent| B["Check your email"]
    A -->|mistake| A
    B -.->|opens link in email| C[Verification page]
    C -->|code accepted| D["Email confirmed, go to sign in"]
    C -->|code rejected| E["Link invalid or expired"]
```

## 4. Screens and states

| Screen | Loading | Empty | Error | Success |
| --- | --- | --- | --- | --- |
| Sign-up | Button shows "Creating account…" and is disabled, so a double-click sends once | Empty form with hints | Messages beside the fields, or a banner for anything else (with a reference number for support). "Server busy" (503) uses the banner with "Please try again in a moment." | "Check your email" |
| Verify | "Confirming your email…" | Link without a code: shown the invalid-link message | Invalid or expired link; other failures say "Something went wrong" with a retry button | "Email confirmed" with a sign-in link |

## 5. Rules the screens follow

- Password: 12 to 128 characters, and not found in a known data breach (the server checks the breach list and answers on the password field).
- Email: at most 1000 characters; the server decides what a valid address is.
- Everything is reachable with the keyboard, fields have visible labels, errors are announced to screen readers, and the password can be shown or hidden.
- Nothing about the form is stored in the browser.

## 6. Out of scope

- Sign-in, forgot password and the devices screen (later PRs).
- A dedicated "Resend verification email" button: out of scope for now ([ADR-0024](../adr/0024-resend-verification-via-repeat-sign-up.md)). Signing up again with the same unverified address already sends a fresh link.
- Password strength meters.

## 7. Open questions

- Re-submitting the sign-up form is a de facto resend: the server sends a new verification link for an unverified address, but at most one email of a kind per account every 5 minutes. A repeat inside that window sends nothing and looks identical. The "Check your email" text therefore says: "Nothing arrived? Check spam, or wait 5 minutes and sign up again with the same details."
- Decided: no dedicated resend button for now; repeat sign-up is the path ([ADR-0024](../adr/0024-resend-verification-via-repeat-sign-up.md)).

## 8. Glossary

| Term | Meaning |
| --- | --- |
| Verification token | The one-time code in the email link. It expires and works once. |
| Problem | The server's standard error shape ([ADR-0005](../adr/0005-api-conventions.md)): a title, a code, a reference number and, for forms, a list of field messages. |
| Breached password | A password that has appeared in a public leak. The server refuses it. |
