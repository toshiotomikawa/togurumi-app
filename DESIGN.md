---
version: alpha
name: Togurumi
description: Android app for quoting amigurumi orders and checking stitch counts in a pasted pattern. Material 3 baseline theme, light only.
colors:
  primary: "#6750A4"
  on-primary: "#FFFFFF"
  secondary-container: "#E8DEF8"
  on-secondary-container: "#1D192B"
  surface: "#FEF7FF"
  on-surface: "#1D1B20"
  on-surface-variant: "#49454F"
  surface-container: "#F3EDF7"
  surface-container-highest: "#E6E0E9"
  error: "#B3261E"
  error-container: "#F9DEDC"
  on-error-container: "#410E0B"
typography:
  title-medium:
    fontFamily: Roboto
    fontSize: 16px
    fontWeight: 500
    lineHeight: 24px
  body-large:
    fontFamily: Roboto
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
  body-small:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
  label-medium:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
rounded:
  xs: 4px
  md: 12px
  full: 9999px
spacing:
  sm: 12px
  md: 24px
components:
  screen:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-large}"
    padding: 24px
  card:
    backgroundColor: "{colors.surface-container-highest}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.md}"
    padding: 24px
  card-round:
    backgroundColor: "{colors.surface-container-highest}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.md}"
    padding: 12px
  card-round-flagged:
    backgroundColor: "{colors.error-container}"
    textColor: "{colors.on-error-container}"
    rounded: "{rounded.md}"
    padding: 12px
  text-warning:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.error}"
    typography: "{typography.body-large}"
  text-secondary:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.body-small}"
  section-title:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.title-medium}"
  text-field:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.xs}"
  button-outlined:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.primary}"
    rounded: "{rounded.full}"
    height: 40px
  button-filled:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.full}"
    height: 40px
  navigation-bar:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.label-medium}"
    height: 80px
  navigation-indicator:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-secondary-container}"
    rounded: "{rounded.full}"
    width: 64px
    height: 32px
---

## Overview

A small working tool for one maker: plain Material 3, no brand layer. The screens are forms and lists of counts, so the design stays quiet and lets warnings carry the colour.

## Colors

The app uses the Material 3 baseline light scheme as Compose ships it (`MaterialTheme()` with no custom scheme, no dynamic colour, no dark theme).

- **Primary (#6750A4):** buttons and focused fields.
- **Surface containers (#F3EDF7, #E6E0E9):** the bottom bar and cards.
- **Error (#B3261E) and error container (#F9DEDC):** anything the maker must check. A round that needs review is an error-container card; summary warnings and unread lines are error text.

## Typography

Roboto through the Material 3 type scale. Values are in dp/sp, written here as px at 1x.

- **Title medium:** section and part titles.
- **Body large:** the default for text and values. A bold weight marks totals and flagged rounds.
- **Body small:** the original pattern line under a flagged round.

## Layout

- Phones first, one column. Every screen scrolls vertically, with 24 px insets and 12 px between items. Cards use 24 px insets; round cards use 12 px.
- Navigation is a Material 3 NavigationBar with three destinations, Orçamento, Receita and Biblioteca, each with an icon and a label. The bar names the screen, so screens carry no repeated headline.
- Each destination keeps its own state (typed values, pasted pattern, open recipe, half-filled form) while another is shown and across rotation.
- The pattern screen reads top to bottom: the paste field, then a summary card (whole-piece total and what to check), then each part with its round cards and unread lines in the order they were pasted, and the part total.
- Biblioteca has three levels inside one destination, with system back going up a level:
  - The list: a search field, a scrolling row of filter chips (Favoritas, then each category), then list items with a 56 px photo, the name, the category and a favourite toggle, in Portuguese alphabetical order. A floating action button at the bottom end adds a recipe; the list ends with 104 px of space (button, margin and a 24 px gap) so the last row clears it. Search, filters and scroll stay as they were after a recipe is opened and closed, and focus returns to the row that was opened (or, if it was deleted, the row now in its place, scrolled into view).
  - The open recipe, in the maker's reading order: photo, name, designer, link to the original post, category with the favourite toggle, materials, final size, abbreviations, parts and rounds (the same cards as the pattern screen, each showing its own instruction, with unread lines in place), assembly, notes. Back, edit and delete are icon buttons at the top; delete asks first in a dialog.
  - The form: the same fields in the same order, the category picked from wrapping filter chips (the seven fixed ones, plus an older free-text one if the recipe has it), a photo picked from the gallery and copied into the app, and Salvar pinned at the top while the fields scroll under it, enabled once the piece has a name. While a save runs, every field and action in the form is disabled; while a picked photo is being copied, Salvar and the photo buttons are.
- Every icon button has a label for screen readers and the same label as a tooltip.
- The keyboard pushes content up (IME padding) so the active field stays visible.

## Elevation & Depth

Flat: cards are tonal (filled containers) with no shadow.

## Shapes

Cards round at 12 px, text fields at 4 px, buttons and the navigation indicator are fully rounded.

## Components

- **Round card:** the round label and the pattern's own total on one row, then worked stitches by type, then increases and decreases. A range of identical rounds shows one round as "Cada volta"; a range whose rounds differ shows the sum and names its first round.
- **Flagged round card:** an error-container colour and a bold label, plus the pattern line and every reason in bold. Screen readers hear "Conferir", since they do not get the colour.

## Do's and Don'ts

- Do use colour and weight together for anything that needs checking, never colour alone.
- Do keep Portuguese interface text short, with each fact shown once per screen.
- Don't add colours outside the scheme; a warning is always the error role.
