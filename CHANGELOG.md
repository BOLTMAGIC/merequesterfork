# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog],
and this project adheres to [Semantic Versioning].

## [1.2.2] - 2026-12-10

- reduced tick usage of the ME Requester: it now sleeps while idle and while waiting for crafting jobs, and only ticks at a configurable rate (`min_tick_rate`/`max_tick_rate`) while working
- Requesters are woken up immediately when their requests change, so reactions stay instant despite sleeping
- cached terminal name, active state and crafting link set per Requester to avoid recomputation every tick
- stack watcher updates now use a key-to-slot hash map instead of scanning all slots
- cached the sorted requester list in the Requester Terminal menu
- requests with missing ingredients are only re-checked every `missing_retry_ticks` (default 100) instead of every tick
- `jobStateChange` is no longer an empty callback: it wakes the requester up so a finished or canceled job is picked up without waiting for the next scheduled tick
- ported the retry behavior of 26.1.2: blocking requests (missing ingredients, no free CPU) back off with a jittered, exponentially growing delay instead of retrying every tick
- added a `CPU` request status: submissions failing with a CPU error code no longer return to idle immediately, they wait until at least one crafting CPU is free
- missing ingredients are now detected from the crafting plan itself instead of only from a failed submission
- cancelling or finishing a crafting job re-reads the stored amount, so the requester no longer thinks the items are already there and skips the request
- inserting crafted items into a slot that was reset while the job was running no longer crashes, the amount is simply dropped
- added a `CPU` entry to the request status tooltip
- a Requester no longer falls back to sleep in the same tick a request state changed, so a canceled or finished crafting job is picked up on the next tick instead of waiting for the next scheduled one
- the retry backoff now also applies when a retry itself ends in another blocking state (missing ingredients or no free CPU), instead of resending the request every 20 ticks
- the retry timing is now transferred to the newly returned blocking state, so the backoff keeps growing instead of restarting at 20 ticks on every transition
- the `CPU` status only retries when a CPU is actually suitable: it must be idle, have enough available storage and its selection mode must allow automatic selection for machine requests
- the Requester is woken up when a watched stack drops below the requested amount, so the stock is refilled again after falling below the configured level

## [1.2.1] - 2026-06-22

- fixed Mixins not loading ([#65](https://github.com/AlmostReliable/merequester/issues/65))

## [1.2.0] - 2026-06-20

- added Russian translation ([#60](https://github.com/AlmostReliable/merequester/pull/60))
- added option to enter fraction digits for fluids in Requester amounts ([#41](https://github.com/AlmostReliable/merequester/issues/41), [#64](https://github.com/AlmostReliable/merequester/pull/64))
- fixed cached resource amounts not being recomputed when Requester changes grids ([#62](https://github.com/AlmostReliable/merequester/pull/62))
- fixed Requester slots no longer accepting ghost items from EMI ([#63](https://github.com/AlmostReliable/merequester/pull/63))

## [1.1.5] - 2024-09-03

- fixed Requester handling jobs on different grids ([#21](https://github.com/AlmostReliable/merequester/issues/21))

## [1.1.4] - 2023-08-23

- initial size of the Requester gui ([#15](https://github.com/AlmostReliable/merequester/issues/15))
- Requester Terminal not accepting size changes when increasing request amount in config ([#15](https://github.com/AlmostReliable/merequester/issues/15))

## [1.1.3] - 2023-07-26

Initial 1.20.1 release!

<!-- Links -->
[keep a changelog]: https://keepachangelog.com/en/1.0.0/
[semantic versioning]: https://semver.org/spec/v2.0.0.html

<!-- Versions -->
[1.2.1]: https://github.com/AlmostReliable/merequester/releases/tag/v1.20.1-forge-1.2.1
[1.2.0]: https://github.com/AlmostReliable/merequester/releases/tag/v1.20.1-forge-1.2.0
[1.1.5]: https://github.com/AlmostReliable/merequester/releases/tag/v1.20.1-forge-1.1.5
[1.1.4]: https://github.com/AlmostReliable/merequester/releases/tag/v1.20.1-forge-1.1.4
[1.1.3]: https://github.com/AlmostReliable/merequester/releases/tag/v1.20.1-forge-1.1.3
