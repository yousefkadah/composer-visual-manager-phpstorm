# Composer Visual Manager for PhpStorm

Manage your PHP Composer dependencies visually. Install, update, remove, and audit packages without leaving PhpStorm.

![PhpStorm](https://img.shields.io/badge/PhpStorm-2024.1%2B-blue)
![License](https://img.shields.io/badge/license-MIT-green)

---

## Highlights

- **Full dependency table** — View all packages with installed/latest versions, update type, security status, and more
- **Install from anywhere** — Packagist, GitHub, or local paths with advanced options
- **One-click updates** — Update individual packages or everything at once
- **Security auditing** — Detect vulnerabilities with `composer audit` integration
- **Framework-aware** — Auto-detects Laravel, Symfony, WordPress, and more with quick actions
- **Project health** — Validate `composer.json`, diagnose issues, and check lock file sync
- **Scripts manager** — Run, add, and edit scripts with quick setup for popular tools
- **License compliance** — Spot restrictive licenses (GPL, AGPL) across all dependencies

---

## Installation

### From JetBrains Marketplace

1. Open PhpStorm
2. Go to **Settings** → **Plugins** → **Marketplace**
3. Search for **Composer Visual Manager**
4. Click **Install**

### From Disk

1. Download the latest `.zip` from [Releases](https://github.com/yousefkadah/composer-visual-manager-phpstorm/releases)
2. Go to **Settings** → **Plugins** → **Install Plugin from Disk**
3. Select the downloaded file

---

## Features

### Dependency Management

View, filter, sort, and manage all your Composer packages in one place. Filter by production or dev dependencies, search by name, and see outdated packages at a glance with color-coded semver indicators.

- Install, update, remove, and rollback packages
- Bump version constraints to match installed versions
- View why a package is installed (dependency chain)

### Package Installation

Search and install packages from three sources:

- **Packagist** — Search the public registry with live results
- **GitHub / VCS** — Install directly from a repository URL
- **Local Path** — Browse and install from a local directory

Advanced options include dev dependency toggle, version pinning, prefer source/dist, and more.

### Security Auditing

Built-in `composer audit` integration to detect known vulnerabilities across all dependencies with CVE identifiers and advisory details.

### Framework Detection

Auto-detects your PHP framework and provides quick actions:

- **Laravel** — Artisan commands, make generators, cache/queue management
- **Symfony** — Console commands, Doctrine, Messenger
- **WordPress** — WP-CLI commands
- **Yii, CakePHP, CodeIgniter, Slim** — Framework-specific tooling

### Scripts Management

- List, run, add, edit, and delete Composer scripts
- Quick tool setup for PHPStan, Rector, Pint, Pest, PHPUnit, PHP-CS-Fixer, PHPMD, Psalm

### Autoload Configuration

- Manage PSR-4/PSR-0 namespaces, classmaps, and file includes
- Dump autoloader with optimization options

### Platform Requirements

- View and manage PHP version and extension requirements
- Quick-add common extensions (mbstring, json, openssl, pdo, curl, etc.)
- Check requirements against your system

### License Compliance

- View all dependency licenses grouped by type
- Warning badges for restrictive licenses (GPL, AGPL, SSPL, EUPL)

### Repository Management

- Add/remove Composer repositories (VCS, Composer, Path, Artifact, Package)

### Laravel Extras

- Manage don't-discover packages, service providers, and aliases

---

## Building from Source

### Prerequisites

- JDK 17+
- Gradle 8.10+

### Build

```bash
./gradlew build
```

### Run in Development

```bash
./gradlew runIde
```

### Package for Distribution

```bash
./gradlew buildPlugin
```

The plugin ZIP will be in `build/distributions/`.

---

## Development

### Project Structure

```
src/main/kotlin/com/yousefkadah/composermanager/
├── model/              # Data classes
├── services/           # Core business logic
│   ├── ComposerService.kt       # Main Composer operations
│   ├── PackagistApiService.kt   # Packagist API integration
│   ├── CommandRunnerService.kt  # Shell command execution
│   └── CacheService.kt          # Package data caching
├── toolwindow/         # Tool window factory and main panel
├── ui/panels/          # UI panel components
├── actions/            # IDE actions
├── listeners/          # File change listeners
└── util/               # Utility classes
```

---

## License

MIT License - see [LICENSE](LICENSE) for details.

## Author

**Yousef Kadah** — [GitHub](https://github.com/yousefkadah)

---

Also available as a VS Code extension: [Composer Visual Manager for VS Code](https://marketplace.visualstudio.com/items?itemName=yousefkadah.composer-visual-manager)
