# Design Learnings — 11 GitHub repos (2027-01-02)

Owner direction: seekho, phir Tool 1 par apply karo. Principles only — no code, assets, branding, or layouts copied from any repo or brand. Zyro keeps its own blue, own branding, Samsung-type clean level, v1.14.78 proportions as the locked base.

## 01 Awesome Design MD (VoltAgent)
Learning: a written design system (tokens: colour roles, type scale, spacing, radius, elevation, do/don't, states) read before building gives consistent UI every time; premium = whitespace + restraint, not decoration.
Tool 1: one token sheet for Compress Video (blue roles, 8pt spacing, radius scale, type sizes) in PROJECT_RULES; every chip/card/slider uses tokens, no ad-hoc sizes/colours.

## 02 Hallmark (Nutlope)
Learning: anti-AI-slop gates — hard floor (contrast, focus, reduced motion, no invented facts, phone layout), reflex defaults banned (purple gradients, identical card rows, bounce everywhere, eyebrow labels, emoji icons), build around the job, audit in a real render.
Tool 1: slop checklist before ship — no gradient/glow, no identical heavy cards, no bounce, real numbers only, 360dp + large font + dark/white render check, fresh-eye critic pass.

## 03 UI/UX Pro Max (nextlevelbuilder)
Learning: decide pattern/style/colours/type/effects/anti-patterns as one system before code; pre-delivery checklist (contrast 4.5:1, no emoji icons, no clipped chips/labels, responsive widths).
Tool 1: decision sheet per screen (Empty/Setup/Running/Complete/Failed) + checklist gate: chips never truncate, selected state visible both themes, touch 48dp.

## 04 Taste Skill (Leonxlnx)
Learning: art direction first — one idea from the subject itself, plain copy, one design system, equal edges, real material, quiet micro-interactions, screenshot look-and-fix loop (fix top 3, look again).
Tool 1: idea = "size you choose, quality kept"; real thumbnail/real MB only; equal 20dp edges; owner screenshot loop is the juror — fix top issues, re-show.

## 05 Scroll World (oso95)
Learning: seamless continuity — no cuts, seams frame-identical, motion driven by the user's own input, reduced-motion respected. (Cinematic 3D itself does NOT fit a utility tool.)
Tool 1: phase changes Empty→Setup→Running→Complete must feel like one continuous surface: same header, same edges, no jump/ghost; progress driven by real work, never fake motion.

## 06 Jakub's Skills — make-interfaces-feel-better (jakubkrehel)
Learning: polish is measurable detail — concentric radius (outer = inner + padding), optical alignment, shadows for elevation / borders for structure, interruptible animation, tabular numbers for changing values, hit areas, motion restraint, review states slowly.
Tool 1: concentric card/chip radius, tabular MB/% so numbers don't jitter, optical centring of play/check icons, 48dp hits, animation only interruptible + ghost-free or none.

## 07 Frontend Slides (zarazhangrui)
Learning: show 3 visual previews and let the owner pick instead of describing style in words; one orchestrated motion moment beats scattered micro-animation; reduced-motion support.
Tool 1: design changes shown as full-view preview first, owner picks; one calm motion language (ripple+haptic) not many effects.

## 08 Diagram Design (cathrynlavery)
Learning: semantic pattern first, then visual type; strict grid geometry (everything divides by the grid); editorial restraint, no decorative shadows; verify geometry with checks.
Tool 1: every size/gap on 4/8dp grid, alignment verified not eyeballed; Original vs Estimated is a comparison pattern — keep it one clean pair, no duplicate lines.

## 09 Archify (tt-a1i)
Learning: validated output — typed spec, validators gate delivery, only a passing version replaces the last good one; claims tied to evidence.
Tool 1: design spec + tests gate each build; last good design (v1.14.78 proportions) is the fallback; never ship a design regression over a good one.

## 10 AI Website Cloner (JCodesMore)
Learning: measure, don't guess — capture every state (rest/pressed/selected/disabled/scroll), exact values, then visual-diff against reference at several widths. (Cloning itself is NOT done; method only.)
Tool 1: reference video frames measured state-by-state (empty, picker 0/1 selected, each tab, running, cancel, complete, failed); diff owner screenshots vs reference before claiming match.

## 11 Google Stitch Skills (google-labs-code)
Learning: DESIGN.md as project constitution; design↔code loop with variants (refine/explore/reimagine) and one theme applied across all screens.
Tool 1: PROJECT_RULES + this file = constitution; variants only as previews for owner; one theme tokens across all Tool 1 phases, dark+white.

## Distilled Tool 1 design law
1. Tokens first, no ad-hoc colour/size/radius. One blue family, own branding.
2. Job first: choose video → choose size → compress → done. Action always visible.
3. No AI-slop: no gradients/glow/identical heavy cards/bounce/emoji icons/invented numbers.
4. Grid + concentric radius + optical alignment + tabular numbers.
5. Chips/labels never truncate; selected visible in both themes; 48dp targets; 4.5:1 contrast.
6. Motion: quiet, interruptible, ghost-free, reduced-motion safe; continuity between phases, no jumps.
7. Real material only: real thumbnail, measured MB, honest estimate.
8. Preview → owner pick → build → screenshot diff → fix top 3 → re-check. Last good design never regressed.
