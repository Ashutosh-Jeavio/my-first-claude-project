# web

## Role
The response envelope, error mapping, request ID, CORS and JSON settings.

## Spec
`docs/specs/TKT-8-query-pipeline-design.md`

## Allowed dependencies
`config`, Spring MVC, and the query components' exception types.

## Forbidden
Returning a stack trace or a provider's message; an origin wildcard.

## Security rules
API-17, API-24, API-30, API-43, SPRING-05, SPRING-07, SPRING-09.
