# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

This is a multi-module Gradle project with Java and Groovy libraries for Seqera platform components.

### Essential Commands
- `./gradlew check` - Run all tests and checks across all modules
- `./gradlew assemble` - Compile all modules
- `./gradlew :module-name:test` - Run tests for a specific module (e.g., `./gradlew :lib-crypto:test`)
- `./gradlew :module-name:build` - Build a specific module
- `make check` - Alternative way to run tests via Makefile
- `make compile` - Alternative way to compile via Makefile

### Dependencies and Analysis
- `make deps` - Show runtime dependencies for all modules
- `make deps module=module-name` - Show dependencies for specific module
- `make deps config=configuration` - Show dependencies for specific configuration (e.g., `make deps config=testRuntimeClasspath`)

## Project Architecture

### Module Structure
This is a library collection (`libseqera`) containing reusable components for Seqera platform projects:

#### Core Libraries
- **wave-api**: API models and DTOs for Wave container service
- **wave-utils**: Utility classes for Wave (Docker helpers, file operations, template rendering)
- **lib-activator**: Conditional activation markers for enabling components based on infrastructure availability
- **lib-crypto**: Cryptographic utilities (asymmetric encryption, HMAC signatures, secure tokens)
- **lib-httpx**: Enhanced HTTP client with automatic retry logic and JWT token refresh
- **lib-mail**: Email functionality with Micronaut integration
- **lib-retry**: Retry mechanisms with exponential backoff
- **lib-pool**: Simple object pooling utilities
- **lib-lang**: Language and type utilities
- **lib-trace**: Tracing and logging utilities
- **lib-commons-io**: Common I/O utilities for logging and streaming
- **lib-jedis-lock**: Redis-based distributed locking using Jedis

#### Messaging & Data Libraries
- **lib-data-queue-redis**: Message queue abstraction with Redis and local implementations
- **lib-data-stream-redis**: Message streaming with Redis Streams and local implementations
- **lib-serde**: Serialization/deserialization utilities
- **lib-random**: Random key generation utilities

#### Testing Support
- **lib-fixtures-redis**: Test fixtures and containers for Redis-based testing

### Technology Stack
- **Java 25** toolchain; libraries that depend on Micronaut target Java 25, the others Java 17
- **Groovy 5.0.8** for implementation and testing
- **Micronaut 5.2.x** (platform 5.2.8) for dependency injection and runtime
- **Spock Framework** 2.5 for testing
- **Gradle 9**, run on a Java 25 JVM (the Micronaut 5 Gradle plugin requires it)
- **Redis/Jedis** for messaging and distributed operations
- **Testcontainers** for integration testing

### Conventions
- Each module has its own `VERSION` file containing the version string
- Each module has a changelog file named `changelog.txt`
- When releasing a new version, update the module's `README.md` to reflect the new version number
- All modules use the `io.seqera` group ID
- Build configurations are centralized in `buildSrc/` with convention plugins:
  - `io.seqera.java-library-conventions` - Base Java library setup
  - `io.seqera.groovy-library-conventions` - Groovy-specific additions
  - `io.seqera.java-test-fixtures-conventions` - Test fixtures support
- Tests use JUnit Platform with Spock Framework
- Micronaut libraries use minimal library plugin configuration
- All Redis-based modules depend on `lib-fixtures-redis` for testing

### Inter-module Dependencies
- Message libraries (`lib-data-*`) depend on `lib-serde` for serialization and `lib-retry` for resilience
- Test modules commonly depend on `lib-lang` for testing utilities
- Redis-based modules use `lib-fixtures-redis` for integration tests with Testcontainers

### Git safety rules
- **NEVER use `git push --force` or `git push --force-with-lease`** — no exceptions, under any circumstances.
- **NEVER push to master (or main) without explicit user consent.**
- Always commit and push as separate steps. Confirm with the user before pushing.
- When asked about git state, always run `git status` / `git log` to verify — never guess or assume.

### Publishing
Libraries are published to Seqera's private Maven repository on S3 using AWS credentials.

### Release Management
- Releases run only on pushes to `master` (protected, updated exclusively via merged PRs) whose merge commit message contains the `[release]` marker
- To release a module: bump its `VERSION` file in a PR and include `[release]` in the PR title / merge commit; merging to `master` publishes it
- `publish.sh` is idempotent — it skips any version already in the repo, so only bumped `VERSION` files are actually published