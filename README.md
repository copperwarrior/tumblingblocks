# Tumbling Blocks

A Minecraft 1.20.1 mod for Fabric and Forge that makes falling blocks and primed TNT use [Valkyrien Skies 2](https://github.com/ValkyrienSkies/Valkyrien-Skies-2) physics instead of vanilla movement.

## What it does

When a block starts falling or TNT is primed, it is given a VS2 physics presence. It moves until it comes to rest, at which point it settles into the nearest available open block position. If no valid position is found it drops as an item.
Parity is kept with vanilla features, with the exception of increased positional forgiveness for settling and the ability to settle on ships.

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
