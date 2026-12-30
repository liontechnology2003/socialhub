# API Contracts

API conventions and OpenAPI contracts live here (SRS §10).

The Phase 1 API Gateway already routes the endpoint catalogue from SRS §10.2 to
the owning services. Business endpoints and their OpenAPI specifications will be
added alongside the corresponding feature phases:

- Phase 2: Auth, Profile, Social Graph endpoints
- Phase 3: Media, Content endpoints
- Phase 4: Feed, Story endpoints
- Phase 5: Notification, Messaging endpoints
- Phase 6: Group endpoints

Standard error format (SRS §10.4) and cursor pagination (SRS §10.6) should be
implemented as shared contracts in the relevant phases.
