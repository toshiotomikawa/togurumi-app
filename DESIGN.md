---
version: alpha
name: Togurumi Orçamento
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
- Navigation is a Material 3 NavigationBar with two destinations, Orçamento and Receita, each with an icon and a label. The bar names the screen, so screens carry no repeated headline.
- Each destination keeps its own state (typed values, pasted pattern) while the other is shown and across rotation.
- The pattern screen reads top to bottom: the paste field, then a summary card (whole-piece total and what to check), then each part's round cards, unread lines and part total.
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
