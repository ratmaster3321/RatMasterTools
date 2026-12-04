# RatMasterTools

A client-side Fabric utility mod for Minecraft 1.21.11.

## Features in this starter build
- Tracks outgoing `/pay` commands and incoming Donut-style payment messages.
- Saves transaction history locally in the Minecraft config folder.
- Shows total sent, received, net, and recent transactions.
- Starts 60-second auction rounds and watches incoming payment messages as bids.
- Supports a minimum bid and a local player blacklist.
- Announces the winning bidder locally when the timer ends.

## Commands
- `/ratmaster3321 pd` — profit dashboard in chat.
- `/ratmaster3321 pd history` — recent transaction history.
- `/ratmaster3321 ac` — start a 60-second auction.
- `/ratmaster3321 ac start [minimum]` — start with a minimum bid (example: `ac start 100K`).
- `/ratmaster3321 ac stop` — stop the active auction.
- `/ratmaster3321 ac blacklist <player>` — ignore a player as a bidder.
- `/ratmaster3321 ac unblacklist <player>` — remove a player from the blacklist.
- `/ratmaster3321 ac status` — show auction status.

## Important limitations
- This is client-side only. It reads payment messages visible to your Minecraft client; it does not access Donut SMP's private server data.
- Auction bids are inferred from incoming payment notifications. A payment is not proof that a player intended to bid, so only use this as a convenience tracker.
- Winner announcements are local chat messages. The mod does not send public chat messages or place bids for you.
- Donut SMP may change its chat format. If the server changes payment wording, the parser may need an update.
- This source project has not yet been compiled or tested in-game. GitHub Actions is included to build it.

## Build
Use Java 21 and Gradle 9.2.1:
`gradle build`

The remapped mod jar will be in `build/libs/`.
