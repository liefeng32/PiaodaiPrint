# Release signing

Official APK releases of Piaodai Print starting with v1.1.0 are signed with a
project-specific open-source release certificate:

- Subject: `CN=Piaodai Print Open Source, OU=Open Source, O=Piaodai Print, L=Local, ST=Local, C=CN`
- Certificate SHA-256: `0B23D8891C736FFEBC1BB53B6D445EFC67F7AB5CC05284140B6B502AB81D91A2`
- Valid until: 2054-05-07

The private key and its password are **not** part of this repository. They are held
offline by the maintainer and must be backed up. Losing the private key means no
future release can update users who installed this certificate's builds.

This signing certificate is distinct from the private build used before the public
open-source release, so an old build cannot be updated in place; uninstall it before
installing this release.

Verify a downloaded APK:

```bash
apksigner verify --print-certs 飘带打印-v1.1.0.apk
```
