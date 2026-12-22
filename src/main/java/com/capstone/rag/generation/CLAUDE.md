# generation

## Role
Answers with Gemini 2.5 Flash and validates the answer.

## Spec
`docs/components/08-generation.md`

## Allowed dependencies
`ChatClient`/`ChatModel` (the only package that may), `contextbuilder` types, `screening`, `config`.
It may build the `com.google.genai.Client` bean that Spring AI uses, to set its timeout.

## Forbidden
Calling the Gemini API or SDK directly, that client included.

## Security rules
PI-14, PI-15, PI-17, PI-20, PI-21, PI-23, PI-24, DATA-11, DATA-33.
