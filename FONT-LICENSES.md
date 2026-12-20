# Bundled fonts

All fonts shipped in `app/src/main/assets/fonts/` are licensed under the **SIL Open
Font License, Version 1.1** and are bundled without modification. Their full license
texts are stored next to the font files.

| Application font slot | Display label | File | Source | License |
|---|---|---|---|---|
| `xingkai` | 马善政楷书 | `MaShanZheng-Regular.ttf` | Google Fonts — `ofl/mashanzheng` | `OFL-MaShanZheng.txt` |
| `kaiti` | 志莽行书 | `ZhiMangXing-Regular.ttf` | Google Fonts — `ofl/zhimangxing` | `OFL-ZhiMangXing.txt` |
| `lishu` | 思源宋体 | `SourceHanSerifCN-Regular.otf` | Adobe Source Han Serif — `SubsetOTF/CN` | `OFL-SourceHanSerif.txt` |
| `lishu_tc` | 思源宋体（繁） | `SourceHanSerifTW-Regular.otf` | Adobe Source Han Serif — `SubsetOTF/TW` | `OFL-SourceHanSerif.txt` |
| `heiti` | 思源黑体 | `SourceHanSansCN-Regular.otf` | Adobe Source Han Sans — `SubsetOTF/CN` | `OFL-SourceHanSans.txt` |
| `caoshu` | 草书 | `LiuJianMaoCao.ttf` | Google Fonts — `ofl/liujianmaocao` | `OFL-LiuJianMaoCao.txt` |

The legacy slot ids (`xingkai`, `kaiti`, `lishu`, …) are kept stable so existing saved
drafts and templates reopen without migration. They are internal identifiers only;
the labels and files above describe the actual open fonts in use.

Downloaded on 2026-12-19:

- Google Fonts repository: <https://github.com/google/fonts>
- Adobe Source Han Serif: <https://github.com/adobe-fonts/source-han-serif>
- Adobe Source Han Sans: <https://github.com/adobe-fonts/source-han-sans>

No proprietary font files are part of this repository. Font fallback to the Android
system serif font is used if a selected font lacks a particular glyph.
