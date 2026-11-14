# OmniShizuku — Gemini & Antigravity Project Instructions

This project includes embedded Elephant-Goldfish Model (EGM) skills and rules.

See [AGENTS.md](./AGENTS.md) for full architecture context, golden rules, and the Elephant-Goldfish Model feature engineering workflow.

## Available Project Skills
- `skills/egm-brainstorm`: Interactive ideation and structured RFC proposals.
- `skills/egm-draft`: Formal software and UI/UX design drafting.
- `skills/egm-review`: Multi-lens review swarm with fresh-context reviewer personas.
- `skills/egm-review-loop`: Iterative review and automated refinement loop.
- `skills/egm-resolve`: Actionable resolution and execution of reviewer findings.
- `skills/egm-bootstrap`: Tree documentation and directory README orchestration.
- `skills/egm-drift-report`: Audit codebase vs documentation drift.

## Available Review Personas
Located in `agents/`:
- `design_critic.md`: Architecture, security, scalability, and lifecycle audit.
- `codebase_details.md`: Alignment with existing codebase implementation and library reuse.
- `implementation_readiness.md`: Pragmatic plan validation.
- `inventive_catalyst.md`: TRIZ-based trade-off elimination.
- `zoom_out.md`: Architectural minimalism and YAGNI enforcement.
- `comprehension.md`, `style.md`, `structural.md`: Clarity and precision.
