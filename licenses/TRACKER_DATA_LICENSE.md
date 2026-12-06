# Tracker Data License (ODbL v1.0 / DbCL v1.0)

OmniShizuku's source code (including the ShizuWall firewall UI and tracker scanner under `manager/src/main/java/moe/shizuku/manager/shizuwall/`) is licensed under the **GNU General Public License v3.0 (GPL-3.0)**; see [LICENSE](../LICENSE).

The bundled tracker signature database asset is data (not software code) and is licensed separately as follows:

## Covered File

| File | Origin |
| --- | --- |
| `manager/src/main/assets/trackers.json` | Adapted from [AhmetCanArslan/ShizuWall](https://github.com/AhmetCanArslan/ShizuWall), derived from the [Exodus Privacy](https://exodus-privacy.eu.org/) tracker database |

## License Terms

- **Database License:** [Open Database License (ODbL) v1.0](ODbL-1.0.txt) (`https://opendatacommons.org/licenses/odbl/1-0/`)
- **Contents License:** [Database Contents License (DbCL) v1.0](https://opendatacommons.org/licenses/dbcl/1-0/)

`manager/src/main/assets/trackers.json` is distributed under those same ODbL v1.0 / DbCL v1.0 terms.

## Attribution Notice (ODbL §4.3)

> Contains information from the [Exodus Privacy](https://exodus-privacy.eu.org/) database, which is made available under the Open Database License (ODbL v1.0). Adapted and bundled offline via [ShizuWall](https://github.com/AhmetCanArslan/ShizuWall).

Exodus Privacy is a French non-profit association. Neither OmniShizuku nor ShizuWall is affiliated with or endorsed by Exodus Privacy.

## Modifications Made

`trackers.json` is a trimmed copy of the upstream Exodus Privacy database (as prepared by ShizuWall), dropping long-form descriptions and documentation fields while preserving tracker IDs, names, categories, websites, and signature strings.

## Offline Only

OmniShizuku never queries the Exodus Privacy API at runtime; tracker scans operate strictly offline against the bundled asset.
