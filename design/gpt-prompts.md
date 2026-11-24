# GPT image prompts — Kurumi "Velvet" restyle

Palette: dark plum #160E1F · violet-black #2B1B3A · amethyst #B794F4 · lavender #C9A8F0 · off-white #F3ECF7

---

## Mascot: Kurumi the cat

**Who she is:** a sleek violet-black cat who keeps you company through late-night movies. Calm, dry and a little aloof, never bubbly. She curls up asleep when your library is empty, tilts her head when nothing is found, and looks mildly unimpressed when something breaks. Elegant adult proportions: no chibi, no kawaii, no big head.

### Step 1: character sheet (generate first, then attach it to every pose prompt)

```text
Character design sheet for an app mascot named Kurumi: a sleek, slender cat with deep violet-black fur (#2B1B3A) that has a soft lavender sheen (#C9A8F0) along the back and tail, glowing amethyst (#B794F4) almond-shaped eyes, and a thin lavender collar with a tiny walnut-shaped charm. Personality: calm, dry, quietly confident, a little aloof, the kind of cat that watches late-night movies with you. Adult proportions (not chibi, not kawaii, no big head). Style: refined flat vector illustration, clean minimal shapes, subtle shading only in purples, thin consistent outlines in dark plum (#160E1F). Palette strictly limited to purples: dark plum #160E1F, violet-black #2B1B3A, amethyst #B794F4, lavender #C9A8F0, and off-white #F3ECF7 for tiny highlights. Show front view, side view and three-quarter view of the same character on a plain soft lavender-gray background. No text.
```

### Step 2: poses (attach the sheet; start every prompt with this line)

```text
Using the attached Kurumi character sheet, same exact character, same purple-only palette (#160E1F, #2B1B3A, #B794F4, #C9A8F0), same style, transparent background, centered, square, no text:
```

| Save as (in `app/src/main/res/drawable-nodpi/`) | Add this | Used for |
|---|---|---|
| `kurumi_hero_mascot.png` | Kurumi sitting upright and poised, tail wrapped around front paws, looking slightly to the side, calm confident expression. | Sign-in screen |
| `kurumi_sitting_art.png` | Kurumi curled on a small dark plum cushion, relaxed, half-closed amethyst eyes, watching something off-screen. | Sign-in / hero art |
| `kurumi_icon_avatar.png` | Head and shoulders only, facing forward, gentle neutral expression, fits inside a circle crop. | Avatar |
| `kurumi_cat_logo.png` | Minimal logo mark: Kurumi's head silhouette in solid amethyst (#B794F4) with negative-space eyes, no outline, no shading, readable at 32px. | Logo |
| `kurumi_expr_happy.png` | Head and shoulders, eyes softly closed in a content smile, ears relaxed. | Success |
| `kurumi_expr_wink.png` | Head and shoulders, one eye winking, slight knowing smile. | Browser / tips |
| `kurumi_expr_sleep.png` | Curled up asleep, eyes closed, tail over nose, calm. | Empty library |
| `kurumi_expr_question.png` | Head tilted, one ear lowered, curious look. | Nothing found |
| `kurumi_expr_exclaim.png` | Ears up, eyes wide and alert, attentive. | Warnings |
| `kurumi_expr_pout.png` | Ears slightly back, eyes looking away, mildly unimpressed. | Errors |

---

## Icons (all 30 in one sheet)

Slice it with `.\tools\slice-gemini-icon-sheet.ps1 -Src "C:\path\to\icon-sheet.png"`. The app tints icons itself (amethyst when active, muted purple otherwise), so the drawn shade only matters for previewing.

```text
A UI icon sheet: exactly 30 icons arranged in a perfectly even grid of 6 columns and 5 rows, every cell the same size, each icon centered in its cell with generous empty space around it. Background is solid flat pure green (#00FF00) everywhere, no gradients, no shadows, no grid lines, no text, no labels, no numbers.

Style: minimal modern outline icons drawn in soft amethyst purple (#B794F4) only, uniform 2px-equivalent stroke weight at 24px scale, rounded line caps and joins, no fills except where noted, no other colors, no 3D, no pixel art, in the style of Lucide or Phosphor regular icons. Consistent optical size across all icons.

Icons in reading order (left to right, top to bottom):
Row 1: home, library (stack of books), folder, settings gear, arrow pointing left, chevron pointing right
Row 2: play triangle (filled purple), pause (two filled bars), skip forward 10 seconds, undo (curved arrow left), redo (curved arrow right), closed-captions "CC" badge
Row 3: playback speed gauge, picture-in-picture, magnifying glass, close X, plus, sort (up and down arrows)
Row 4: refresh (circular arrow), cloud, trash can, log out (door with arrow), info (i in a circle), star
Row 5: video camera, TV screen, checkmark, user (head and shoulders), headphones, sun
```

If GPT adds labels or uneven spacing, reply: "Remove all text and make every cell exactly the same size."

---

## App icon

```text
App icon for a movie streaming app named Kurumi: the silhouette of a sleek cat's head in solid amethyst (#B794F4) with a subtle lavender (#C9A8F0) edge highlight, centered on a deep plum (#160E1F) square background, minimal flat vector, no text, no gradients, no shadows, generous padding so it survives a circular crop, crisp at 48px.
```
