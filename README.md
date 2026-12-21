# Drape (Fabric, Minecraft 1.21.11)

A client-side mod that replaces **your** cape with your own PNG or GIF, with an optional MP3 sound.
Other players do not see it.

## Build the jar
Install a Java 21 JDK (for example from adoptium.net), unzip this folder, open a terminal in it, then run:

- Windows: `gradlew.bat build`
- macOS / Linux: `sh gradlew build`

The first build downloads Minecraft and takes a few minutes. The mod is
`build/libs/drape-1.0.0.jar` (not the `-sources` file).

No Java on your PC? Put this folder in a GitHub repository (including the hidden `.github` folder).
The Actions tab builds it, and the jar is attached to the run as `drape-jar`.

## Install
1. Install Fabric Loader for 1.21.11 (fabricmc.net/use).
2. Put `drape-1.0.0.jar` and Fabric API (1.21.11 version) in your `mods` folder.

## Use
- Press **K** in a world to open the menu. The Gallery tab links to a cape site.
- Drag a PNG or GIF onto the menu to add and equip it.
- Drag an MP3 onto the menu to give the selected cape a sound.
- Click **Delete** twice to remove a cape.
- Change the key with the button at the bottom right (or in Options > Controls).
- Drag a `.ttf` onto the menu to use your own font. The default is Inter.
- Press **F5** to see your cape. Cape must be ON in Options > Skin Customization.

## Files
PNG/GIF: 10x16 to 4096x4096, up to 10 MB, GIF up to 120 frames. MP3: up to 10 MB.
Any picture is cropped to the cape shape. A 2:1 image (64x32, 128x64, ...) is treated as a
ready-made cape texture.

Inter font: SIL Open Font License (see `assets/drape/font/OFL.txt`).
