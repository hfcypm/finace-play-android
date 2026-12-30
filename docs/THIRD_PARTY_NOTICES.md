# Third-party notices

## NavCore (derived from Alibaba ARouter)

The `:core:router-api`, `:core:router-annotations`, and `:core:router-compiler` modules contain a source-level adaptation of [Alibaba ARouter](https://github.com/alibaba/ARouter), upstream baseline commit `08b926a5cd603721afbef95efd30884ba25b5a65`.

- License: Apache License 2.0.
- Full text: retained in each module and packaged at `META-INF/LICENSE`.
- Attribution and downstream changes: `NOTICE` in each module and `META-INF/NOTICE`.
- Modified source files carry an explicit downstream modification header.
- The code is rebranded as NavCore under `io.navcore.router`; this does not imply Alibaba endorsement.

Other dependencies (AndroidX, OkHttp, Gson, JavaPoet, JUnit and Robolectric) retain their upstream artifacts and license metadata through their Maven coordinates. Re-check the resolved dependency graph and license terms for every release; this file is not a complete automated SBOM.

The repository-wide license for original finace-play-android code must be selected by the repository owner before public Maven distribution. NavCore's Apache-2.0 license does not automatically license unrelated original modules.
