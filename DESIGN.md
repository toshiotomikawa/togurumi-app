---
version: beta
name: Togurumi
description: Android app for quoting amigurumi orders, checking stitch counts in a pasted pattern and keeping a recipe library. Warm atelier look taken from the Togurumi shop: cream paper, chocolate ink, olive actions, brick hearts. Light only.
colors:
  primary: "#5f6b3a"
  olive-dark: "#4f5b33"
  olive-soft: "#e7e8d3"
  on-olive: "#fbf6ec"
  cream: "#faf4ea"
  cream-2: "#f3e9da"
  card: "#fffcf7"
  choc: "#5b3a22"
  choc-2: "#7a5a40"
  body: "#6a5545"
  leaf: "#8f9a62"
  brick: "#c4642c"
  line: "#e6d8c4"
  line-strong: "#c9b293"
  gold: "#b48a5a"
  error: "#922c39"
  error-soft: "cream-2 with 12 % of error"
typography:
  title-large:
    fontFamily: Fraunces (SOFT 100)
    fontSize: 28px
    fontWeight: 600
    lineHeight: 36px
  title:
    fontFamily: Fraunces (SOFT 100)
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
  body:
    fontFamily: Nunito Sans
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
  small:
    fontFamily: Nunito Sans
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
  label:
    fontFamily: Nunito Sans
    fontSize: 14px
    fontWeight: 700
    lineHeight: 20px
rounded:
  small: 8px
  medium: 16px
  large: 24px
  pill: 9999px
spacing:
  xs: 8px
  s: 16px
  m: 24px
  l: 32px
  xl: 48px
motion:
  easing: cubic-bezier(0.22, 1, 0.36, 1)
  quick: 160ms
  standard: 280ms
---

## Overview

A working tool for one maker that should be a pleasure to open. Everything that sets the look lives in one file, `ui/theme/Theme.kt`: the palette, the two type families, the spacing, sizes and corners, and the motion. No other file writes a colour, a dp value, a font size or an animation timing; `LookRulesTest` fails the build if one does.

## Colors

The palette is the shop site's. Screens sit on cream; cards are parchment (cream-2) with no outline and no shadow; text fields are paper-white (card). Olive marks the main actions and the chosen chip; brick marks a favourite heart. Text uses chocolate for titles and values and brown (body) for the rest; every text colour meets WCAG AA (4.5:1) on every ground it sits on. Gold and leaf are only for drawings and ornaments, never for text.

Anything the maker must check uses the error red on the error-soft ground, always with bold as well, never colour alone. The launcher icon cannot read Kotlin, so its colours are copied into `res/values/colors.xml`, and a test keeps them equal to the palette.

## Typography

Fraunces, softened, for titles (28 and 20 sp). Nunito Sans for everything else (16 and 14 sp). Those four sizes are the only ones. Both fonts are bundled (SIL Open Font License, texts in `assets/licenses`). The bottom bar's labels grow with the phone's font setting up to 130 %, so a word never breaks in two; all other text grows freely and wraps.

## Layout

- Phones first, one column. Every padding, gap and size is a multiple of 8 dp. Screens have 24 dp insets on all four sides, gaps are 16 dp, cards use 24 dp insets (round cards 16 dp).
- Navigation is a bottom bar with three destinations, Orçamento, Receita and Biblioteca, each with a drawn icon (a price tag with a heart, a ball of yarn with a hook, a little bunny) and a label. The bar names the screen, so screens carry no repeated headline.
- Each destination keeps its own state while another is shown and across rotation.
- Orçamento: the fields, then each material named "Material N" with its own Remover, then the quote. "Para a cliente" (price, deposit, remainder) comes first, then a stitch ornament, then "Cálculo interno". A value that is not a number is marked on its own field as well as in the message. Before anything is typed, a bear with a coin and one kind line.
- Orçamento also opens two more places, with system back going up: "Calcular pela receita" (choose a library recipe, then its setup: what is still missing, the main yarn, each part's yarn and join, other materials, with the total time and "Usar no orçamento" pinned at the bottom) and "Amostras, fios e ajustes" (chips for the three panes: timed 50-stitch samples with their history, yarns with price, weight and length, and the settings). Once a recipe fills the quote, a short line under the hours and under each material says whether the number was calculated or typed over, with a button to put the recipe's number back.
- Receita: the paste field, then a summary card (olive when all is read and right, pink when something needs checking), then each part with its round cards and unread lines in the order they were pasted. Wrong counts are pink cards; lines the reader could not read are parchment cards with red bold text. Before anything is pasted, a ball of yarn with a hook and one kind line.
- Biblioteca has three levels, with system back going up a level:
  - The list: a search field, a scrolling row of chips (Favoritas, then each category with its emoji) that runs to the screen's edge, then rows with a 56 dp photo (a soft bear when there is none), the name, the category with its emoji and a heart. An empty library shows a bunny with a ball of yarn and "Nenhuma receita ainda"; a search with no results shows a peeking cat and "Nada encontrado". The add button sits at the bottom end; the list ends with 104 dp of space so the last row clears it.
  - The open recipe: back, edit and delete stay pinned at the top while the recipe scrolls; then photo, name, designer, link to the original post, category with the heart, a stitch ornament, and the sections in the maker's reading order.
  - The form: Salvar pinned at the top; the fields, the photo and the category chips under it.
- Every icon button has a label for screen readers and the same label as a tooltip. Drawings that carry meaning have a description; decorative ones sit beside text that says the same, and are marked as decorative in the code.
- Every tap target is at least 48 dp each way.

## Motion

One easing (the site's, a quick start that settles softly) and two durations, 160 ms for small things and 280 ms for screens and rows. Screens cross-fade with a slight grow; library levels slide in from the side they lead to; list rows fade and slide into place; buttons sink a little while pressed; a heart gives a little hop when chosen; short toasts ("Receita salva 🧶", "Receita apagada 🍂") rise at the bottom. When the phone's "remove animations" setting is on, screens swap at once and nothing moves.

## Do's and Don'ts

- Do take every colour, size and timing from the theme file.
- Do use colour and weight together for anything that needs checking.
- Do keep Portuguese interface text short, with each fact shown once per screen.
- Don't let decoration hide a number or slow a task: drawings appear only on empty screens.
