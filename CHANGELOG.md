<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# nest-js-framework-support Changelog

## [Unreleased]

## [1.0.0] - 2026-11-30

### Added

- Inspections for controllers, injectables and modules that are not registered in any module
- Quick fix "Register in module…" that adds a controller, provider or module to a module and inserts the import
- Inspections for guards, pipes, interceptors, exception filters and middleware that are not bound anywhere,
  with quick fixes to register them globally, apply them to a controller or apply middleware in a module
- Inspection and quick fix for enhancers that are missing `@Injectable()`
- Gutter icons to navigate from a controller, provider or module to the modules using it
- File-based indexes for NestJS decorators and root modules (`NestFactory`, `CommandFactory`)

### Changed

- Classes in module metadata are matched by the class they resolve to, not by name: import aliases work and
  same-named classes in different files or applications no longer hide each other
- The quick fix prefers the static `@Module({...})` metadata over `DynamicModule` objects returned from `forRoot()`
  and never writes into arrays declared in other files
- The quick fix works lazily (no module scanning during highlighting), makes the target file writable and
  can be undone in all changed files at once
- Added imports respect the file's quotes and semicolons, are placed below license headers, avoid name clashes
  and use the `.js` suffix with `node16` / `nodenext` module resolution
- The plugin requires IntelliJ-based IDEs 2024.2 or newer (previously 2024.1) and is built with JDK 21

### Fixed

- Wrong inspection name for injectables and missing inspection descriptions
- Warning stayed after the quick fix for `DynamicModule` objects returned through a variable

## [0.0.9] - 2026-09-28

### Added

- Increased performance with indexes

## [0.0.8] - 2026-09-01

### Fixed

- Fixed issue with the file creation

## [0.0.7] - 2026-08-26

### Added

- Inspection for modules to check are they used or imported correctly
- Controllers inspection now can check both dynamic and static modules

## [0.0.6] - 2026-05-20

### Added

- Support for intellij platforms 2026.2

## [0.0.5] - 2026-05-12

### Fixed

- Fixed resolver file creation

## [0.0.4] - 2026-05-10

### Added

- Support for intellij products 2026
- Added support for graphql resolvers in file creation

### Fixed

- Renamed plugin name to fit the requirements
- Fixed stub errors and optimized stub search

## [0.0.3] - 2026-02-11

### Added

- Inspection for controllers to check do they exist in any module

## [0.0.2] - 2026-01-27

### Fixed

- Bug when nest icons were appearing in non-nest projects
- Added missing schematic label

## [0.0.1] - 2026-01-19

### Added

- Framework detection for NestJS projects via nest-cli.json
- File templates: Controller, Service, Module, Pipe, Guard
- NestJS CLI schematic integration
- Custom file icons for NestJS files
- Project generator with package manager selection
- Module builder for NestJS modules
- File validation for new NestJS files

[Unreleased]: https://github.com/COCONUTmkII/nest-js-idea/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.9...v1.0.0
[0.0.9]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.8...v0.0.9
[0.0.8]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.7...v0.0.8
[0.0.7]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.6...v0.0.7
[0.0.6]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.5...v0.0.6
[0.0.5]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.4...v0.0.5
[0.0.4]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.3...v0.0.4
[0.0.3]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.2...v0.0.3
[0.0.2]: https://github.com/COCONUTmkII/nest-js-idea/compare/v0.0.1...v0.0.2
[0.0.1]: https://github.com/COCONUTmkII/nest-js-idea/commits/v0.0.1
