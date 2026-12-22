# security

## Role
API-key authentication for every route.

## Spec
`docs/specs/TKT-8-query-pipeline-design.md`

## Allowed dependencies
`config`, Spring Security, the servlet API.

## Forbidden
A public route; storing or logging a key; comparing keys in other than constant time.

## Security rules
API-01, API-02, API-06, API-11, API-30, WEB-70, DATA-33.
