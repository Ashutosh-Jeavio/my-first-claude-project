# contextbuilder

## Role
Builds the screened, delimited context for the model.

## Spec
`docs/components/07-context-builder.md`

## Allowed dependencies
`retrieval` types, `screening`, `JTokkitTokenCountEstimator`.

## Forbidden
`ChatModel`; interpolating chunks into instruction text.

## Security rules
RAG-16, DATA-12, PI-02, PI-12, PI-13, PI-17.
