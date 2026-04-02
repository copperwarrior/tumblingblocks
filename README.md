[![Build](https://github.com/shipwrights/tumblingblocks/actions/workflows/build.yml/badge.svg)](https://github.com/shipwrights/tumblingblocks/actions/workflows/build.yml)

# Tumbling Blocks

A Minecraft 1.20.1 mod for Fabric and Forge that makes falling blocks and primed TNT use [Valkyrien Skies 2](https://github.com/ValkyrienSkies/Valkyrien-Skies-2) physics instead of vanilla movement.

## What it does

When a block starts falling or TNT is primed, it is registered as a VS2 physics entity. It tumbles and collides until it comes to rest, then settles into the nearest available block position. If no position is found it drops as an item.

Falling blocks inherit the rotation of any ship they detach from. They can settle on ships as well as in the world. Vanilla parity is otherwise preserved: bubble columns push and pull blocks, flowing water carries them, anvils deal fall damage, and TNT still explodes on schedule.

## Requirements

| Dependency | Version |
|---|---|
| Minecraft | 1.20.1 |
| Valkyrien Skies 2 | 2.4.0 or later |
| Fabric Loader *(Fabric)* | 0.14.24 or later |
| Fabric API *(Fabric)* | 0.90.7+1.20.1 or later |
| Forge | 47.2.0 or later |
| Architectury API | 9.1.12 or later |

## License

Apache-2.0 — see [LICENSE](LICENSE).
