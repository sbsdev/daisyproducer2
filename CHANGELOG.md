# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- Sort `GET /api/documents` by `id`, `modified_at`, `title` or `author`.
  For example, `?sort=-modified_at,title` lists the most recently modified
  documents first and orders ties by title.

## [0.9.43] - 2026-12-22

### Changed
- The comment of a version with image descriptions shows the book type,
  the target audience and whether there were character descriptions
- Address the users with "du" and call the book types "Literarisch" and
  "Sachlich"
- Tell the model how to use the character descriptions, so that it names
  the people it recognizes in an image

### Removed
- The mail about the image descriptions no longer mentions images with
  little surrounding text

### Fixed
- Starting the image descriptions no longer fails with "Bad Request"
  after changing the book type or the target audience

## [0.9.42] - 2026-12-15

### Added
- Describe the images of a document with a local LLM, from the new tab
  "Bildbeschreibungen". The descriptions end up in a new version and
  the user gets a mail when they are done. Requires `:base-url`,
  `:mail-host`, `:mail-sender`, `:mail-prefix` and
  `:image-descriptions` in the config

### Changed
- Keep the hyphenations in the daisyproducer2 database instead of
  accessing the database of the retired hyphen-keeper through a view.
  The test server no longer shares, and changes, the hyphenations of
  production. Requires running the migrations (`migrate`)
- Deleting a global word also deletes its hyphenations, unless another
  word still uses them

### Fixed
- Deleting a local word or a hyphenation no longer deletes the
  hyphenation while a global word or a local word of another document
  still uses it (#153)
- After a failed export the hyphenation tables and the local tables are
  exported again on the next change, instead of only after a restart
- A confirmed local word that is changed to not local has to be
  confirmed again, instead of staying in the local words for good. The
  words that got stuck that way show up for confirmation again (#154)

## [0.9.41] - 2026-10-19

### Added
- REST endpoint `GET /api/statistics` to read the statistics about
  unknown words, as JSON or with `format=csv` as a file for Excel (#94)

## [0.9.40] - 2026-10-19

### Added
- Record the number of words and of unknown words for both grades when
  the first version of a document is uploaded, to see how well the
  dictionaries cover new books over the years (#94)

### Changed
- Keep only the first statistics entry per document and grade of the
  old system, which recorded one every time words were confirmed.
  Back up `statistics_documentstatistic` before deploying, the deleted
  entries cannot be restored

## [0.9.39] - 2026-10-16

### Added
- Documentation of the database schema, generated from the live database

### Changed
- Store all document metadata, products, states and versions as utf8, so
  that characters outside latin1 (dashes, typographic quotes, …) are no
  longer replaced with `?`. Requires running the migrations (`migrate`)
- Stricter ISBN check in the ABACUS import and the REST API: only an
  ISBN-10 may end with the check digit `X`, and only in upper case. The
  migration upper cases the existing ISBNs

### Fixed
- Image names that differ only in umlauts or case (`kröte.jpeg` and
  `krote.jpeg`) no longer overwrite each other in the database
- Documents with statistics from the old system can be deleted again. The
  statistics are kept, without the document

## [0.9.38] - 2026-09-08

### Added
- Pipeline 2 script to convert a DTBook to eBraille

### Changed
- Pass daisyproducer2 version to dtbook2sbsform

### Fixed
- Pass the end notes setting to the volume splitter, so that volumes are split
  correctly for large print with end notes at the end of the document

## [0.9.37] - 2026-06-16

### Added
- Babashka script to compare braille output between servers, with `:document-ids` filtering option

### Fixed
- Missing whitelist export after local word deletion

## [0.9.36] - 2026-06-02

### Added
- REST endpoint to add a document

## [0.9.35] - 2025-12-24

### Fixed
- Prevent updates to `production-series` and `production-series-number` if the ABACUS import is not for a PS product

[Unreleased]: https://github.com/sbsdev/daisyproducer2/compare/0.9.43...HEAD
[0.9.43]: https://github.com/sbsdev/daisyproducer2/compare/0.9.42...0.9.43
[0.9.42]: https://github.com/sbsdev/daisyproducer2/compare/0.9.41...0.9.42
[0.9.41]: https://github.com/sbsdev/daisyproducer2/compare/0.9.40...0.9.41
[0.9.40]: https://github.com/sbsdev/daisyproducer2/compare/0.9.39...0.9.40
[0.9.39]: https://github.com/sbsdev/daisyproducer2/compare/0.9.38...0.9.39
[0.9.38]: https://github.com/sbsdev/daisyproducer2/compare/0.9.37...0.9.38
[0.9.37]: https://github.com/sbsdev/daisyproducer2/compare/0.9.36...0.9.37
[0.9.36]: https://github.com/sbsdev/daisyproducer2/compare/0.9.35...0.9.36
[0.9.35]: https://github.com/sbsdev/daisyproducer2/compare/0.9.34...0.9.35
