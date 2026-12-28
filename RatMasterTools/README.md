# RatMaster Tools (Fabric 1.21.11)

Client-side Fabric mod project. Press **U** to open RatMaster Tools. It includes a visual on/off switch, tier cycling, a local test trigger, and listeners for chat messages shaped like `ers16 paid you $1M.`.

## Build

Requires JDK 21 and internet access for Gradle/Fabric dependencies:

```bash
gradle build
```

The mod jar will be in `build/libs/`.

## Notes

- This is the first source build, not a finished cinematic renderer yet. It establishes the menu, payment-message detection, amount parsing, tier matching, and test trigger.
- The chat parser currently expects the exact `paid you $AMOUNT` pattern. Server-specific formatting may need a small adjustment after testing.
- The large cinematic visual effects are the next implementation stage; this starter does not yet render the promised full-screen 3D-style animations.
