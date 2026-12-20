# Spec Delta

## Purpose

Keep website filtering and protection work responsive, predictable and bounded across network and lifecycle changes.

## ADDED Requirements

### Requirement: Consistent website rules
Enabled filtering SHALL apply the same normalized adult, exact, parent-domain and wildcard rules to observable browser addresses and routed DNS queries, including private browsing. The system MUST disclose coverage limits without collecting browsing history.

#### Scenario: Change a rule while browsing
- **WHEN** the user blocks a domain or wildcard matching an open site
- **THEN** the next supported address check or routed lookup uses the updated rule even with cached answers, and unrelated domains continue to work
- **AND** editing an address, opening a new tab and navigating Back cannot trigger a redirect loop

#### Scenario: A private tab hides its address
- **WHEN** the browser withholds the address
- **THEN** the enabled DNS shield still rejects matching routed lookups and no page content is searched to recover the address
- **AND** help identifies limits for cached pages, private addresses and encrypted DNS outside the tunnel

### Requirement: Selective feed filtering
The short-video control SHALL exit confirmed YouTube Shorts, Instagram Reels and Facebook Reels while preserving normal videos, messages, search and navigation.

#### Scenario: A feed loads in place
- **WHEN** an enabled feed appears through a content-only update or after a missed transition
- **THEN** a fresh matching foreground check triggers one exit and a subsequent verification
- **AND** a feed tab label or stale event from another app alone triggers no action

### Requirement: Truthful service status
The app SHALL distinguish saved shield choices, consent, loading, degraded operation and a working tunnel. A failed start or stop MUST release resources and persistent alerts.

#### Scenario: Connectivity changes
- **WHEN** an active network changes, an upstream times out or VPN authorization is withdrawn
- **THEN** allowed lookups use available fallback resolvers where possible, revoked tunnels stop and restoring protection requires valid consent

### Requirement: Responsive and bounded work
Inventory, icon decoding, history aggregation, backup I/O and domain loading SHALL leave the UI responsive. Service and screen work MUST be bounded by its lifecycle, with no leaked windows, accessibility objects or duplicate workers.

#### Scenario: Stress the app
- **WHEN** a large inventory loads alongside the bundled domain list, a backup runs, screens rotate and service connections cycle
- **THEN** the UI thread performs none of those heavy operations, unchanged lists remain stable and repeated visits reuse valid cached results
- **AND** hidden charts stop refreshing, screen-off foreground polling stops and discarded service instances retain no windows, callbacks or node references
