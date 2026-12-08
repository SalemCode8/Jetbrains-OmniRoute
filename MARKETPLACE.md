# OmniRoute Agent Marketplace Listing Draft

## Short summary

OmniRoute coding agent for JetBrains AI

## Description

OmniRoute Agent connects JetBrains IDEs to a self-hosted OmniRoute server and adds a coding agent to JetBrains AI/Air through the Agent Client Protocol (ACP).

Features:

- ACP v1 agent for the JetBrains AI/Air agent selector
- OmniRoute model selector loaded from `/v1/models`
- Thinking level selector with `reasoning_effort` support
- Streaming chat responses and tool-call activity
- Project-scoped autonomous tools for reading, searching, editing, deleting, and running commands
- API key storage in IntelliJ Password Safe
- Assisted ACP registration with owner-only key file permissions

Requirements:

- IntelliJ-based IDE 2024.3 or newer
- Access to an OmniRoute server
- OmniRoute API key

Source code: https://github.com/SalemCode8/Jetbrains-OmniRoute

## Suggested tags

- AI
- Coding Assistant
- ACP
- LLM
- Developer Tools

## Screenshots

Generated assets live in `marketplace/screenshots/`:

- `01-air-omniroute-session.png` — real captured Air/OmniRoute session window, resized to 1200 x 760
- `02-model-selector.png` — model selector feature mockup
- `03-thinking-selector.png` — thinking level feature mockup
- `04-tool-activity.png` — tool activity feature mockup

Recommended size: 1200 x 760 px or larger, consistent aspect ratio, no personal information.

## First upload

1. Build signed ZIP:

   ```bash
   ./gradlew test verifyPlugin buildPlugin signPlugin verifyPluginSignature
   ```

2. Open https://plugins.jetbrains.com/author/me
3. Choose **Add new plugin**.
4. Upload ZIP from `build/distributions/`.
5. Paste description from this file.
6. Add screenshots and tags.
7. Submit for review.

## Updates

After the first manual publication:

1. Create Marketplace token at https://plugins.jetbrains.com/author/me/tokens
2. Bump `pluginVersion` in `gradle.properties`.
3. Run:

   ```bash
   export ORG_GRADLE_PROJECT_intellijPlatformPublishingToken=...
   ./gradlew publishPlugin
   ```

## Required GitHub secrets for release workflow

- `PRIVATE_KEY`
- `PRIVATE_KEY_PASSWORD`
- `CERTIFICATE_CHAIN`
- `PUBLISH_TOKEN`
