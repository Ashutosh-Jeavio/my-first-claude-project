# generation

## Role
Answers with Gemini 2.5 Flash and validates the answer.

## Spec
`docs/components/08-generation.md`

## Allowed dependencies
`ChatClient`/`ChatModel` (the only package that may), `contextbuilder` types.

## Forbidden
Calling the Gemini API or SDK directly.

## Security rules
PI-14, PI-15, PI-17, PI-20, PI-21, PI-23, PI-24, DATA-11, DATA-33.
