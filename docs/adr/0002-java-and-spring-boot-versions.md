# ADR-0002: Java and Spring Boot versions

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

The spec proposed Java 21 and the latest Spring Boot 3.x. Open-source support for Spring Boot 3.5, the last 3.x line, ended on 2026-06-30. The project owner asked for the safest Spring Boot version.

## Decision

- Spring Boot **4.1.x**, starting at 4.1.3.
- Java **25** (LTS).
- Spring Modulith **2.1.x**, starting at 2.1.3.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Spring Boot 4.1.3 (chosen) | Supported until 2027-07-31; has had several patch releases | Support ends five months before 4.2 |
| Spring Boot 4.2.0 | Supported until 2027-12-31 | First release of its line, only weeks old |
| Spring Boot 4.0.10 | Longest in use of the 4.x lines | Open-source support ends 2026-12-31 |
| Spring Boot 3.5.16 | Matches the original spec | No open-source security fixes |

Java 21 was the alternative to Java 25. Java 25 is also LTS and is already installed on the development machine.

## Consequences

- Plan an upgrade to a later minor line before 2027-07-31.
- Compatibility of springdoc-openapi (3.x) with this line is to be confirmed during Slice 0 scaffolding.
- Superseded by ADR-0028: Spring AI leaves the stack, so no Spring AI version is chosen. The MCP library choice (open decision (a)) must check compatibility with this line.
- CI uses Java 25.

## Sources

Release and support dates: <https://endoflife.date/api/spring-boot.json>, read 2026-12-05.
