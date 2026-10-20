# eufymake-lib

Build eufyMake Studio projects (`.empf`) in Kotlin and write them, so an app can export straight to eufyMake: the
layers arrive placed, with their inks and print settings, instead of being dragged in and lined up by hand.

Made for cardSTUDIO's "Export to eufyMake", and usable from any JVM app. The format was worked out from eufyMake Studio
1.21.09 and projects it saved, and every file is written the way eufyMake writes its own.

## Features

- **A small DSL** for projects: layers stack in the order they're added, each with an ink mode or as a raised texture.
- **Real units**: positions and sizes are `Length`s (`63.mm`, `2.5.inches`), sizes can come from a `Resolution`
  (`Resolution(pixels = 4000, per = 89.9.mm)`), and positions can be measured from any corner of the bed.
- **Everything eufyMake's menus offer for an image layer**: all eight ink modes with pass counts, quarter-turn
  rotation, pattern textures in gloss or colour from 0.3 to 2 mm, and the project's material, print quality and print
  order.
- **Large images**: PNGs are stored as they are, never re-encoded, and the file is streamed through the cipher, so a
  project of whole-page layers (about 130 MB) is written without holding a second copy of it in memory.
- **Safe writes**: the file appears complete or not at all, with progress reporting and cancellation by interrupt.
- **A reader and checker** (`EmpfFile`) to read any locally saved project back and list what would stop eufyMake
  opening or printing it.

## Usage

```kotlin
val project = eufyMakeProject("8 cards") {
    print = PrintSettings(Material.PLASTIC, PrintQuality.HIGH, PrintOrder.SEQUENTIAL) // the defaults
    resolution = Resolution(pixels = 4000, per = 89.9.mm) // size images from their pixels

    // One whole-page PNG per layer, the page turned landscape in the bed's bottom-right corner (the E1's 0,0).
    fun LayerBuilder.page() {
        rotation = Rotation.ANTICLOCKWISE
        from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm)
    }
    image(PngImage.read(whitePng)) { page(); ink = Ink.White() }
    image(PngImage.read(colorPng)) { page() } // colour (CMYK) is the default ink
    texture(PngImage.read(depthPng)) { page(); thickness = 0.3.mm; ink = TextureInk.GLOSS }
}
project.writeTo(Path.of("8 cards.empf")) { fraction -> progress.value = fraction }
```

- `image(png) { ... }` and `texture(png) { ... }` take `at(x, y)` or `from(corner, x, y)`, and `size(w, h)`, `width(w)`
  or `height(h)` (the other side follows the image), or else the layer's or project's `resolution`. Sizes are the
  footprint on the bed, after `rotation`.
- `offset(x, y) { ... }` moves everything inside it, e.g. a page of cards laid out from the page's corner.
- `PngImage.read(path)` keeps the file's bytes; `PngImage.encode(bufferedImage)` encodes an image made in memory.
- `project.layersOutsideBed` lists layers that stick out of the print area.
- `EmpfFile.read(path).problems()` checks a written file; `.layers` and `.print` read it back.

`writeTo` takes a few seconds for a large project, so call it off the UI thread. Opening the result in eufyMake is up
to the app (e.g. `Desktop.getDesktop().open(file)`).

## Architecture

- `com.isycat.eufymake`: the public API. `EufyMakeProject` and its DSL (`ProjectBuilder`, `LayerBuilder`), the layer
  model (`Layer`, `ImageLayer`, `TextureLayer`, `Bounds`, `Rotation`, `Corner`), `Ink` and `TextureInk`,
  `PrintSettings` with `Material`, `PrintQuality` and `PrintOrder`, `Bed`, `Length` and `Resolution`, `PngImage`, and
  the reader `EmpfFile`.
- `com.isycat.eufymake.format`: the file format, all internal.
  - `Container`: the header and AES-256-GCM encryption with eufyMake's offline key.
  - `EmpfWriter`: the zip, laid out and streamed as eufyMake writes it.
  - `CanvasJson` and `ProjectInfoJson`: the Fabric.js canvas and the project metadata.
  - `Geometry`: canvas units (50 per inch) and rotated placement.
  - `InkFields`: ink modes as stored.
  - `PngDataUrl` and `QuickImageHash`: images as base64 data URLs, and eufyMake's `_cacheHash` of them.
  - `Thumbnail` and `Images`: the project list picture.
  - `LayerReader`: canvas objects back into layers.

The format itself, field by field, is written up in the
[eufyMake .empf format doc](https://claude.ai/code/artifact/4ae43056-cc0e-4576-b601-3b2c4a03b2fc).

## Requirements

JDK 21+. The only dependency is kotlinx-serialization-json.

## Build & Test

```
./gradlew check          # ktlint, detekt and the tests: the bar for every change
./gradlew ktlintFormat   # fix formatting

# Optional checks against real files, skipped without the properties:
./gradlew test --tests '*SavedProjectTest' -Pempf.example=<a project eufyMake saved locally>
./gradlew test --tests '*SheetExportTest' -Pempf.sheetSpec=<cards.json> -Pempf.sheetOut=<project.empf>
```

`SheetExportTest` builds a project the way cardSTUDIO's export does, from a list of card images, and is the quickest
way to make a file to try in eufyMake.

## Using it from cardSTUDIO

Like compose-lib: add this repository as a git submodule and include it as a composite build, so local changes are
picked up without publishing.

```kotlin
// settings.gradle.kts
includeBuild("eufymake-lib") {
    dependencySubstitution {
        substitute(module("com.github.isycat:eufymake-lib")).using(project(":"))
    }
}

// the module that exports
dependencies { implementation("com.github.isycat:eufymake-lib:v1.0.0") }
```

## Roadmap

- Other beds and the rotary attachment (their eufyMake product ids aren't known yet).
- eufyMake's custom ink mode and sticker mode.
- Free rotation, if layouts ever need it.
