# TestDataIQ - Product Requirements (Initial Scope)

Written for: the project author and reviewers of the AI-assisted engineering capstone.

## Problem

Testers and developers need realistic, varied, and edge-case-rich test data. Hand-writing
it is slow, and simple random generators miss the boundary conditions that expose bugs.

## Goal

Generate synthetic test data from a described schema, with an AI assistant that proposes
test scenarios and boundary values, and expose the schema and boundary tooling through an
MCP server so that AI clients can use it directly.

## Users

- Test engineers who need data sets for manual and automated tests.
- Developers who want boundary-value and edge-case inputs for their own code.
- AI clients (via MCP) that need schema-aware tools.

## In scope (planned)

1. **Schema input:** a user describes or supplies a data schema (fields, types, constraints).
2. **Scenario proposals:** an LLM, reached through OpenRouter, proposes test scenarios for the schema.
3. **Synthetic data generation:** data is produced for each scenario and returned to the user.
4. **MCP server tools:**
   - `get_supported_schema` - reports which schema types and constraints the generator supports.
   - `get_boundary_values` - returns boundary values for a given field type and constraints.
5. **Web UI:** a React frontend that talks to the backend through `/api`.

## Out of scope for initialization

- Implementing any of the features above. Initialization only creates the project skeleton,
  builds, and documentation.
- Storing user credentials in the repository or in chat. API keys come from environment variables.

## Non-functional requirements

- No hardcoded secrets. The OpenRouter key is read from `OPENROUTER_API_KEY`.
- Each component builds and tests independently with its own toolchain (Maven or npm).
- Fixed local ports: backend 8085, MCP server 8086, frontend 5173.
