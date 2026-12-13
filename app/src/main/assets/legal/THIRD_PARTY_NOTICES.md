# NiroWear third-party notices

NiroWear application source is MIT-licensed. Third-party components retain their own license terms; required license, copyright and data-source materials are packaged in the APK under `assets/legal/`.

| Component | Terms and attribution |
|---|---|
| AndroidX, Compose, Wear, Room, Activity, Lifecycle and other AndroidX runtime components | [Apache-2.0](LICENSE-809fa1ed2145.txt); [copyright headers](ATTRIBUTIONS.txt); [native-code attribution](ANDROIDX-NATIVE-NOTICES.txt) |
| Material Keyboard/Voice vectors | [Apache-2.0](MATERIAL_ICONS_LICENSE.txt), [Google attribution and SVG conversion notice](MATERIAL_ICONS_NOTICE.txt) |
| CommonMark and table/autolink extensions 0.33.0 | [BSD-2-Clause](COMMONMARK-BSD-2-Clause.txt), Copyright 2015 Atlassian Pty Ltd |
| autolink-java 0.12.0 | [MIT](AUTOLINK-MIT.txt), Copyright 2015 Robin Stocker |
| ZXing core 3.5.4 (pairing QR encode, and the decoder the JVM test scans the rendered pixels with) | [Apache-2.0](LICENSE-809fa1ed2145.txt), Copyright ZXing Authors |
| Kotlin standard library 2.4.10 | [Apache-2.0](KOTLIN-LICENSE.txt), [copyright](KOTLIN-COPYRIGHT.txt), [ThreeTenBP BSD terms](KOTLIN-THREETENBP-BSD-3-Clause.txt), [Boost terms](KOTLIN-BOOST-1.0.txt) |
| kotlinx.coroutines 1.9.0 | [License](COROUTINES-LICENSE.txt), [NOTICE](COROUTINES-NOTICE.txt) |
| kotlinx.serialization 1.13.0 | [License](SERIALIZATION-LICENSE.txt), [NOTICE](SERIALIZATION-NOTICE.txt) |
| OkHttp 5.5.1, Okio 3.18.1, JSpecify 1.0.0 and Guava listenablefuture 1.0 | [Apache-2.0](KOTLIN-LICENSE.txt), [copyright headers](ATTRIBUTIONS.txt), [Harmony-derived Base64 attribution](APACHE-HARMONY-NOTICE.txt), [HttpComponents-derived status-code attribution](APACHE-HTTPCOMPONENTS-CORE-NOTICE.txt) |
| JetBrains annotations 23.0.0 | [Apache-2.0](JETBRAINS-ANNOTATIONS-LICENSE.txt) |
| DataStore repackaged protobuf-javalite 4.28.2 | [Packaged BSD terms](DATASTORE-PROTOBUF-BSD-3-Clause.txt), [full protobuf copyright/license](PROTOBUF-UPSTREAM-SUPPLEMENTAL.txt) |
| Public Suffix List data bundled by OkHttp | [MPL-2.0](MPL-2.0.txt), [NOTICE](PUBLIC_SUFFIX_LIST-NOTICE.txt), [corresponding unmodified source list](PUBLIC_SUFFIX_LIST.dat) |
| Google Play Services SDK components bundled transitively via `androidx.wear:wear-remote-interactions:1.2.0` (`com.google.android.gms:play-services-base:17.5.0`, `play-services-basement:18.10.0`, `play-services-tasks:17.2.0`, `play-services-wearable:17.1.0`) | Android Software Development Kit License |

Public Suffix List source is supplied here and inside the APK. Its MPL obligations do not require publishing independent NiroWear application source.

JLaTeXMath (ru.noties:jlatexmath-android:0.2.0, GPL-2.0 with independent-module linking exception) IS bundled in release builds: it typesets LaTeX and its font assets ship under assets/org/scilab/forge/jlatexmath/. The linking exception text in assets/legal/JLATEXMATH-GPL.txt explicitly permits linking this unmodified library with independent modules (NiroWear's MIT source) to distribute the resulting executable (the shipped APK) under NiroWear's terms, while GPL-2.0 governs JLaTeXMath itself. The full GPL-2.0 text is packaged at assets/legal/GPL-2.0.txt, the library notice and corresponding source details at assets/legal/JLATEXMATH-GPL.txt, and the bundled font licences at assets/legal/JLATEXMATH-OFL.txt, assets/legal/JLATEXMATH-KNUTH-LICENSE.txt and assets/legal/JLATEXMATH-DSROM-LICENSE.txt. MicroTeX is not bundled in this configuration.

Keep applicable notices with copies of the application. Only the APK is a manually uploaded release asset; no separate legal ZIP or private audit archive is needed.
