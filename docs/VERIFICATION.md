# Forge release verification

The starting revision was `6c736f90392f18cc6ce39cbeaf4b763d4d7b8275` on main with local changes, including the grimoire. The pre-edit working tree was saved separately before cleaning. The old replay build reproduced the installed 1.1.2 JAR byte for byte.

| Artifact | SHA-256 |
| --- | --- |
| `immersive-enchanting-1.1.2.jar` | `d924607f71dd112e07e4a00785cbac0dead48424afe1ceb704cd5cf1f24acdef` |
| Initial refactor, `immersive-enchantment-1.1.2.jar` | `19e3f589458f28102b6779b03074ce014a22f7a8c4ae2c5cbb5afc1d17ee3090` |
| Revised grimoire and white borders, `immersive-enchantment-1.1.2.jar` | `ed37c6b603b27ba38daac1f9f8aaa2460b14d369c7ce6d6f7c9fa1dd45af7f24` |

The recorded checks below cover the initial refactor. After the book layout and border changes, all 53 JUnit tests, the archive check and the default packaged client tour passed. The 48 new captures passed the strike mask checks, including white borders for every judgement and both mixed chord rows. The optional integrations, dedicated server and upgrade suite were not rerun for this UI revision.

## Reproduction

The checkout supports Minecraft 1.20.1, Forge 47.4.23 and Java 17. No other loader project or CI release job was present. These are the tasks used with the local Gradle wrapper, run serially.

```sh
./gradlew build runGameTestServer runClient -PsmokeTest --offline
./gradlew clean build reobfSmokeAgentJar runGameTestServer --offline
./gradlew runGameTestServer -PcompatMods=apotheosis --offline
./gradlew runGameTestServer -PcompatMods=easymagic --offline
python3 tools/check_release.py /path/to/previous.jar
python3 tools/check_strike_masks.py /path/to/packaged-instance
```

The first command was run on the old tree. The packaged runs used the reobfuscated production mod and a separate test-only companion when driving inputs. The QA companion registers `immersive_enchanting_smoketest:oversized_sword` with a 1.8× fixed transform. Install only the distribution JAR for regular play.

## What changed and how to inspect it

- The baseline at 1280 × 720 used GUI scale 3, the work and overhead play cameras, and a diamond sword. `TableSceneRenderer.onRenderLevelStage` captured the projection after solid blocks and submitted item, book and depth-tested tracks after block entities. Labels had a separate projection. The old `strike_*` shots exercised item responses before the live chart.
- In `src/main/java/com/otectus/immersiveenchantment/client/render/`, `table/TableHudOverlay.java` projects the strike row for the local player. `LaneLayout.java` supplies each note, rim and key center. `RitualRenderer.playfield` draws the dark wells, moving runes, opaque outlines and contact marks after the physical item pass. `table/BookPageLayout.java` supplies drawing and inverse hit tests. `table/CostRow.java` takes the selected server offer or the confirmed debit.
- `client/table/TableFocus.java` and `TableInput.java` own setup, revision invalidation, view changes and cleanup. `session/TableContextService.java` and `RitualSessionManager.java` retain server transactions. No score formula, pattern version, timing window or wire version changed.
- Use the local evidence gallery's **Baseline** and **Release** frames for the same phases. The reference offer requires level 30, spends three levels and three lapis, and binds Unbreaking III and Looting II on a perfect run. The additional silent book attempt fails and spends one of each under the default policy.
- The scripted four-lane chart is injected only in the QA companion. It freezes practice time around a 1500 ms chord, then sends key events for six judgement cases. The diagnostic frame is separate from clean captures. The actual paid session is independently checked against the server.
- The fixed five-tap trace scores 64.25, with 64.6% accuracy and best combo 3. The incremental replay at 30, 60 and 144 FPS includes a 250 ms stall. It compares against batch scoring. Display latency requires a separate measurement.

## Environment and limits

The packaged clients used isolated Xvfb displays, software OpenGL and a null audio device. The offline namespaces prevented external authentication calls and the local narrator backend failed to initialize. Verification covers displayed text and programmatic descriptions. Sound quality, spoken output and a first-time human playtest remain unverified.

The test sword stresses a conventional Forge model. Arbitrary custom renderers, external camera and shader mods, third-party API consumers, an exhaustive language and HUD combination matrix and simultaneous human observers were outside the measured runs. The resize sequence used 854 × 480, 1920 × 1080, 2560 × 1080 and 1280 × 720. The captures during resize are stills at the actual framebuffer sizes. Videos use a fixed 1280 × 720 capture area.

The smoke JSON includes frame-time percentiles. Client concurrency, software rendering, recording and differing fixture lengths confound comparisons with the development baseline. There is no controlled allocation or dense-chart performance result. Keep the original backup for rollback as described in [UPGRADE.md](UPGRADE.md).

## Recorded checks

| Check | Observed result |
| --- | --- |
| Build and archive | All 52 JUnit tests passed. One distribution JAR with one Forge mod, 5 languages with matching keys, the expected mixins and refmap, and 19 retained API class files. Public descriptors matched the pre-edit JAR. |
| Forge | All 30 required GameTests passed, including the extended full-inventory collection, retry and duplicate-operation checks. Both optional adapter GameTest runs also passed before the last client-only fitting adjustment. |
| Packaged clients | The default tour, Easy Magic and Apotheosis passed. Each adapter owned its expected table. The default tour captured 48 PNGs including the original 15 states, a settled empty book, a blocked quote, actual judgements, failure, collision tests and diagnostic geometry. |
| Layering | At GUI scale 3 the frozen glint frame has key centers at 507, 597, 687 and 777 physical pixels, identical to the four target X coordinates. The timing line is at Y 477. All 3,050 opaque rim samples survived the ordinary sword, glint, trident, oversized test sword and chord at 1499, 1500 and 1501 ms. This includes 728 samples on the jade circle. |
| Dedicated play | One local client joined the matching dedicated server, paid one level and one lapis, collected the reward and rehearsed without a debit. The server and client exited normally. |
| Upgrade and recovery | The old copy, upgrade and both restarts retained level 37, 19 carried lapis, First Binding with its original completion timestamp, and a distant chest with 33 lapis and a Looting II sword beside an enchanting table. Both TOMLs matched byte for byte. Lane two remained J, reduced motion stayed on and timing assist remained 1.1. The original JAR also loaded a separate pre-upgrade copy. |
| Pack override | An old-namespace language pack changed the Read label to Inspect. The client verified the override following a resource reload. |

The reduced-motion client run alongside several software-rendered clients scored 79.45 in the screen-mode perfect-input scenario and received a Frayed outcome. Two full-binding assertions failed. Client and server agreed on the score, result and charge. The scripted client pumps due input through real key events at render time, so this test is sensitive to stalls. The fixed-timestamp trace and rim checks exercise different properties. The concurrent result is included in the evidence as `concurrent-reduced/result.json`.

On an isolated rerun using the same distribution and QA JARs the reduced-motion screen ritual scored 100 with a full binding and best combo 40. The screen tour rolls a new offer after the previous attempt. The second run had a different chart, so it does not establish the cause of the first failure. The fixed world-practice chart is the reproducible timing and layering fixture.
