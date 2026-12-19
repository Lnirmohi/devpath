# Refresh and Logout: High-Level Design

- **Covers:** Slice 1 step 2b. Decisions are in [ADR-0029](../adr/0029-refresh-rotation-grace-and-logout.md) (proposed). It builds on [login-and-sessions-hld.md](login-and-sessions-hld.md).
- **Status:** design only; nothing is built yet. Everything is **proposed** except the grace behaviour, which the architect chose.

## 1. Summary

A signed-in browser holds two things: a short pass (the access token, 10 minutes) and a long card (the refresh token, 30 days, in a cookie the page cannot read). When the pass runs out, the browser shows the card and gets a new pass and a new card. Logout tears up the card.

This step adds that exchange (`refresh`) and `logout`. The hard part is two browser tabs showing the same old card at the same moment.

## 2. Real-world analogies

- **Refresh** is a coat check that swaps your ticket: hand over the old ticket, get a new ticket and a new coat tag. The old ticket is stamped "used".
- **The grace window** is the clerk letting a second person with the same just-stamped ticket through the door, but giving them only a day pass, not a new ticket.
- **Reuse detection** is the clerk noticing the same old ticket come back an hour later: someone copied it, so the clerk cancels the whole account at that desk.

## 3. Goals and non-goals

Goals:

- Keep a device signed in without asking for the password again.
- Two tabs refreshing at once must not log the user out (TabSafe, server half).
- A copied card stops working the moment either copy is used after the grace window.
- Logout ends the session on the server, not just in the browser.

Not in this step: the list of devices, ending another device's session, password reset, login throttling, and the browser-side tab coordination.

## 4. Big picture

```mermaid
sequenceDiagram
    participant A as Tab A
    participant B as Tab B
    participant S as Server
    Note over A,B: Both tabs hold the same old card (cookie)
    A->>S: refresh (old card)
    B->>S: refresh (old card)
    S-->>A: new pass + new card (cookie set)
    S-->>B: new pass only (no new card)
    Note over A,B: The browser's cookie is now the new card
```

The server decides which tab wins. If Tab B's request is claimed first, B gets the new card and A gets only a pass.

## 5. Key flows

**Refresh, normal.** The server finds the card, stamps it used, makes a child card, sets it as the cookie and returns a new pass.

**Refresh, second tab inside 10 seconds.** The card was stamped used a moment ago. The server returns a new pass and no cookie.

**Refresh, card used long ago.** The server cancels the session and every card in it, writes a security event, clears the cookie and answers "sign in again".

**Refresh, anything else wrong** (unknown, expired, cancelled). The same plain "sign in again" answer, cookie cleared. It does not say which.

**Logout.** The server cancels the session and its cards, clears the cookie and answers "done". It answers "done" even if there was no valid card, so a second tab logging out is not an error.

## 6. Key decisions

- **Grace gives a pass, not a card.** No second card is created, so a copied card inside the window earns only 10 minutes, nothing lasting.
- **One winner.** The stamp is a single conditional database update, so with many requests at once exactly one wins.
- **Same answer for every failure.** An attacker learns nothing about which cards exist.
- **Logout is always "done".**

## 7. Security and failure behaviour

| Situation | Result |
| --- | --- |
| Two tabs refresh together | One gets a new card; the other gets a pass only |
| Old card replayed after 10 seconds | Session and family revoked; `REFRESH_REUSE` recorded; cookie cleared; 401 |
| Missing, unknown, expired or revoked card | 401, cookie cleared, same message |
| Request without the CSRF header or with a foreign Origin | 403 before anything else runs (existing guard) |
| Logout without a valid card | 204, cookie cleared |
| The reply with the new card never arrives | Next refresh looks like a replay; the session ends and the user signs in again (accepted cost, ADR-0029) |

## 8. Glossary

| Term | Meaning |
| --- | --- |
| Access token ("pass") | Short-lived signed token sent with each API call. |
| Refresh token ("card") | Long-lived random value in an `HttpOnly` cookie, stored hashed on the server. |
| Rotation | Replacing the card with a new one on every refresh. |
| Family | All cards descended from one login. |
| Grace window | The 10 seconds after a card is used in which a second use is tolerated. |
| Reuse detection | Treating a used card shown after the window as stolen. |
| TabSafe | The spec's name for not logging users out when two tabs refresh at once. |

## 9. Limitations

- Passes cannot be cancelled early; after logout the pass works for up to 10 minutes (ADR-0012).
- A card replayed inside the 10-second window gets a 10-minute pass.
- The browser-side tab coordination (one tab refreshes, others listen) arrives with the frontend PR.
