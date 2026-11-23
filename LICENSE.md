# License

Copyright (C) 2026 Jakub Mendyka

This repository is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.

The full license text is in [`COPYING`](COPYING).

SPDX-License-Identifier: `GPL-3.0-or-later`

## Third-party components

These are not covered by the GPL; each keeps its own license:

- The battery icon (`app/src/main/res/drawable/ic_charge_limit.xml`, also drawn in `ic_launcher_foreground.xml` and `tile_preview.xml`) uses the path of the "battery charging full" icon from Google's Material Icons, licensed under the Apache License, Version 2.0 (https://www.apache.org/licenses/LICENSE-2.0).
- The Gradle wrapper (`gradlew`, `gradle/wrapper/gradle-wrapper.jar`) is part of Gradle, licensed under the Apache License, Version 2.0.
- The APK includes AndroidX (Jetpack Compose, Wear Compose, Wear Tiles, ProtoLayout and others) and the Kotlin standard library and coroutines, all licensed under the Apache License, Version 2.0. They are fetched by Gradle at build time and are not part of this repository.
