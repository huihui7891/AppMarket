#!/usr/bin/env python3
"""Architecture guard for Gradle module edges, Miuix version alignment and top-bar sites."""

from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]

EXPECTED_PROJECT_EDGES = {
    "domain": set(),
    "data": {"domain"},
    "app/shared": {"domain", "kyant-backdrop"},
    "app/android": {"app:shared", "data", "domain"},
    "app/desktop": {"app:shared", "data", "domain"},
}

# Reviewed screen-level expanded-content adapters. The actual toolbar in each remains the
# centralized Miuix GlassTopAppBar; keep this list in sync with structural UI migrations.
EXPECTED_DIRECT_SCREEN_TOP_BARS: set[str] = set()
EXPECTED_CUSTOM_COLLAPSIBLE_SCREEN_SCAFFOLDS = {
    "screen/AppDetailScreen.kt",
    "screen/TodayArticleScreen.kt",
    "screen/OobeScreen.kt",
}

# Composite controls are kept in this inventory while the screen migration is staged. The guard
# reports direct screen imports/calls instead of claiming that the whole UI has already moved.
COMPOSITE_BASIC_MIUix_SYMBOLS = {
    "AlertDialog",
    "BasicComponent",
    "Button",
    "Card",
    "Checkbox",
    "Dialog",
    "Dropdown",
    "DropdownArrowEndAction",
    "IconButton",
    "InfiniteProgressIndicator",
    "LinearProgressIndicator",
    "ListItem",
    "NavigationBar",
    "NavigationBarItem",
    "NavigationRail",
    "NavigationRailItem",
    "PullToRefresh",
    "RadioButton",
    "SearchField",
    "Scaffold",
    "SegmentedButton",
    "Slider",
    "Switch",
    "Tab",
    "TabRow",
    "TextButton",
    "TextField",
}
COMPOSITE_EXCLUDED_MIUix_SYMBOLS = {
    "ButtonDefaults",
    "CardDefaults",
    "CheckboxDefaults",
    "DropdownDefaults",
    "GlassTabRowDefaults",
    "RadioButtonLocation",
    "SliderDefaults",
    "SwitchDefaults",
    "TextFieldDefaults",
}

# UpdatesScreen intentionally keeps this one direct Card call: the in-progress summary needs a
# separate capsule material/color layer that BackgroundAwareCard does not provide.
REVIEWED_SCREEN_COMPOSITE_EXCEPTIONS = {
    ("screen/UpdatesScreen.kt", "Card"),
}
MIGRATED_SCREEN_COMPOSITE_SYMBOLS = {
    "ArrowPreference",
    "GlassSegmentedTabRow",
    "PullToRefresh",
    "RadioButtonPreference",
    "TextField",
}


def fail(message: str) -> None:
    print(f"FAIL: {message}", file=sys.stderr)
    raise SystemExit(1)


def project_edges(relative: str) -> set[str]:
    text = (ROOT / relative / "build.gradle.kts").read_text(encoding="utf-8")
    edges: set[str] = set()
    for match in re.finditer(
        r"\b(?:api|implementation|compileOnly|runtimeOnly)\s*\(\s*projects\.([\w.]+)", text
    ):
        edges.add(":".join(match.group(1).split(".")))
    edges.update(
        match.group(1)
        for match in re.finditer(r'\bproject\(\s*"[:]([^\"]+)"\s*\)', text)
    )
    return edges


def kt_files(relative: str):
    return (ROOT / relative).rglob("*.kt")


def relative_to_ui(path: Path) -> str:
    return path.relative_to(ROOT / "app/shared/src/commonMain/kotlin/com/app/market/ui").as_posix()


def check_module_edges() -> None:
    for module, expected in EXPECTED_PROJECT_EDGES.items():
        actual = project_edges(module)
        if actual != expected:
            fail(f"{module} project edges changed: expected {sorted(expected)}, got {sorted(actual)}")

    shared = ROOT / "app/shared/src/commonMain/kotlin"
    data = ROOT / "data/src"
    domain = ROOT / "domain/src"
    checks = (
        (shared, r"com\.app\.market\.data(?:\.|\b)", "app/shared commonMain must depend on domain contracts, not data"),
        (data, r"com\.app\.market\.ui(?:\.|\b)|top\.yukonga\.miuix", "data must not depend on UI/Miuix"),
        (domain, r"com\.app\.market\.(?:data|ui)(?:\.|\b)|top\.yukonga\.miuix", "domain must not depend on data/UI/Miuix"),
    )
    for root, pattern, message in checks:
        for path in root.rglob("*.kt"):
            if re.search(pattern, path.read_text(encoding="utf-8")):
                fail(f"{message}: {path.relative_to(ROOT)}")


def check_miuix_version() -> str:
    catalog = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    versions = catalog.split("[versions]", 1)[1].split("[", 1)[0]
    version = re.search(r'^miuix\s*=\s*"([^\"]+)"', versions, re.MULTILINE)
    if not version:
        fail("version catalog has no [versions].miuix")

    libraries = catalog.split("[libraries]", 1)[1].split("[", 1)[0]
    miuix_lines = [line for line in libraries.splitlines() if re.match(r"^[\w.-]*miuix[\w.-]*\s*=", line)]
    if not miuix_lines:
        fail("version catalog has no Miuix artifacts")
    drift = [line.strip() for line in miuix_lines if 'version.ref = "miuix"' not in line]
    if drift:
        fail("Miuix artifacts must share the catalog version: " + "; ".join(drift))
    return version.group(1)


def function_region(source: str, name: str) -> str:
    match = re.search(r"\bfun\s+" + re.escape(name) + r"\s*\(", source)
    if not match:
        return ""
    end_candidates = [
        position
        for marker in ("\n@Composable", "\n/**")
        if (position := source.find(marker, match.end())) >= 0
    ]
    end = min(end_candidates) if end_candidates else len(source)
    return source[match.start():end]


def check_top_bar_ledger() -> tuple[set[str], set[str]]:
    ui_root = ROOT / "app/shared/src/commonMain/kotlin/com/app/market/ui"
    direct_sites: set[str] = set()
    collapsible_sites: set[str] = set()
    direct_pattern = re.compile(
        r"import\s+top\.yukonga\.miuix\.kmp\.basic\.(?:TopAppBar|SmallTopAppBar)\b"
        r"|(?<!Glass)\b(?:TopAppBar|SmallTopAppBar)\s*\("
    )
    collapsible_pattern = re.compile(r"\bCollapsibleMarketScaffold\s*\(")
    glass_calls: set[str] = set()

    for path in ui_root.rglob("*.kt"):
        text = path.read_text(encoding="utf-8")
        relative = relative_to_ui(path)
        if relative.startswith("screen/"):
            if direct_pattern.search(text):
                direct_sites.add(relative)
            if collapsible_pattern.search(text):
                collapsible_sites.add(relative)
        if re.search(r"\bGlassTopAppBar\s*\(", text):
            glass_calls.add(relative)

    if direct_sites != EXPECTED_DIRECT_SCREEN_TOP_BARS:
        fail(
            "review direct screen top-bar sites: expected "
            f"{sorted(EXPECTED_DIRECT_SCREEN_TOP_BARS)}, got {sorted(direct_sites)}"
        )
    if collapsible_sites != EXPECTED_CUSTOM_COLLAPSIBLE_SCREEN_SCAFFOLDS:
        fail(
            "review custom collapsible scaffold sites: expected "
            f"{sorted(EXPECTED_CUSTOM_COLLAPSIBLE_SCREEN_SCAFFOLDS)}, got {sorted(collapsible_sites)}"
        )
    if glass_calls != {"component/MarketScaffold.kt"}:
        fail(f"GlassTopAppBar implementation must remain centralized: got {sorted(glass_calls)}")
    owner = (ui_root / "component/MarketScaffold.kt").read_text(encoding="utf-8")
    owner_functions = {
        "AdaptiveTopAppBar": "MarketGlassTopAppBar",
        "CollapsibleContentTopAppBar": "MarketGlassTopAppBar",
        "MarketScaffold": "AdaptiveTopAppBar",
        "CollapsibleMarketScaffold": "CollapsibleContentTopAppBar",
        "MainTabScaffold": "MarketGlassTopAppBar",
    }
    for function, callee in owner_functions.items():
        if not re.search(r"\b" + re.escape(callee) + r"\s*\(", function_region(owner, function)):
            fail(f"{function} must use the shared {callee} path")
    glass_seam = function_region(owner, "MarketGlassTopAppBar")
    if len(re.findall(r"\bGlassTopAppBar\s*\(", glass_seam)) != 1:
        fail("MarketGlassTopAppBar must contain the single Miuix GlassTopAppBar call")
    for required in (
        "progressiveBlur = false",
        "backdrop = null",
        "alpha = progress().coerceIn(0f, 1f)",
        "progressiveTextureBlur(",
    ):
        if required not in glass_seam:
            fail(f"MarketGlassTopAppBar is missing shared blur behavior: {required}")
    return direct_sites, collapsible_sites


def is_composite_miuix_symbol(package: str, symbol: str) -> bool:
    if symbol in COMPOSITE_EXCLUDED_MIUix_SYMBOLS or symbol.endswith("Defaults"):
        return False
    if package in {"preference", "glass", "navigation", "window", "dialog", "overlay"}:
        return not symbol.startswith(("remember", "is"))
    return symbol in COMPOSITE_BASIC_MIUix_SYMBOLS


def check_screen_composite_controls() -> dict[str, set[str]]:
    """Inventory direct composite Miuix screen dependencies for staged migration review."""
    ui_root = ROOT / "app/shared/src/commonMain/kotlin/com/app/market/ui"
    findings: dict[str, set[str]] = {}
    import_pattern = re.compile(
        r"^import\s+top\.yukonga\.miuix\.kmp\.(?P<package>basic|glass|navigation|preference|window|dialog|overlay)"
        r"\.(?P<symbol>[A-Za-z_]\w*)(?:\s+as\s+(?P<alias>[A-Za-z_]\w*))?\s*$"
    )
    call_pattern = re.compile(
        r"\btop\.yukonga\.miuix\.kmp\.(?P<package>basic|glass|navigation|preference|window|dialog|overlay)"
        r"\.(?P<symbol>[A-Za-z_]\w*)\s*\("
    )

    for path in ui_root.rglob("*.kt"):
        relative = relative_to_ui(path)
        if not relative.startswith("screen/"):
            continue
        text = path.read_text(encoding="utf-8")
        symbols: set[str] = set()
        for line in text.splitlines():
            match = import_pattern.match(line.strip())
            if match and is_composite_miuix_symbol(match.group("package"), match.group("symbol")):
                symbol = match.group("symbol")
                alias = match.group("alias")
                symbols.add(symbol if not alias else f"{symbol} as {alias}")
        for match in call_pattern.finditer(text):
            if is_composite_miuix_symbol(match.group("package"), match.group("symbol")):
                symbols.add(match.group("symbol"))
        if symbols:
            findings[relative] = symbols

    for relative, symbols in findings.items():
        direct_migrated = {
            symbol.split(" as ", 1)[0]
            for symbol in symbols
            if symbol.split(" as ", 1)[0] in MIGRATED_SCREEN_COMPOSITE_SYMBOLS
        }
        if direct_migrated:
            fail(f"screen bypasses the app-level composite seam in {relative}: {sorted(direct_migrated)}")

    for relative, symbol in REVIEWED_SCREEN_COMPOSITE_EXCEPTIONS:
        symbols = findings.get(relative, set())
        if symbol not in symbols:
            fail(f"reviewed screen composite exception disappeared: {relative}:{symbol}")

    preference_owner = (ui_root / "component/AppArrowPreference.kt").read_text(encoding="utf-8")
    if len(re.findall(r"\bMiuixArrowPreference\s*\(", preference_owner)) != 1:
        fail("AppArrowPreference must remain the single Miuix ArrowPreference owner")

    radio_owner = (ui_root / "component/AppRadioButtonPreference.kt").read_text(encoding="utf-8")
    if len(re.findall(r"\bMiuixRadioButtonPreference\s*\(", radio_owner)) != 2:
        fail("AppRadioButtonPreference must remain the sole Miuix radio-preference owner")

    text_field_owner = (ui_root / "component/AppTextField.kt").read_text(encoding="utf-8")
    if len(re.findall(r"\bTextField\s*\(", text_field_owner)) != 1:
        fail("AppTextField must remain the single Miuix TextField owner")
    direct_text_fields = []
    for path in (ui_root / "screen").rglob("*.kt"):
        text = path.read_text(encoding="utf-8")
        if re.search(r"import\s+top\.yukonga\.miuix\.kmp\.basic\.TextField\b|(?<![A-Za-z])TextField\s*\(", text):
            direct_text_fields.append(relative_to_ui(path))
    if direct_text_fields:
        fail("screen bypasses AppTextField: " + ", ".join(sorted(direct_text_fields)))

    tab_owner = (ui_root / "component/TabCapsuleMaterial.kt").read_text(encoding="utf-8")
    if len(re.findall(r"\bGlassSegmentedTabRow\s*\(", tab_owner)) != 2:
        fail("AppSegmentedCapsuleTabs must own both Miuix GlassSegmentedTabRow rendering branches")

    refresh_owner = (ui_root / "component/AppPullToRefresh.kt").read_text(encoding="utf-8")
    if len(re.findall(r"\bPullToRefresh\s*\(", refresh_owner)) != 1:
        fail("AppPullToRefresh must remain the single Miuix PullToRefresh owner")
    if len(re.findall(r"\brememberPullToRefreshState\s*\(", refresh_owner)) != 1:
        fail("AppPullToRefresh must own refresh-state creation")

    print("REVIEW: screen direct composite Miuix controls (migration ledger; not all are migrated):")
    if not findings:
        print("  none")
    else:
        for relative in sorted(findings):
            entries = []
            for symbol in sorted(findings[relative]):
                marker = " [reviewed exception]" if (relative, symbol.split(" as ", 1)[0]) in REVIEWED_SCREEN_COMPOSITE_EXCEPTIONS else ""
                entries.append(symbol + marker)
            print(f"  {relative}: " + ", ".join(entries))
    return findings


def main() -> None:
    check_module_edges()
    version = check_miuix_version()
    direct, custom = check_top_bar_ledger()
    composite_controls = check_screen_composite_controls()
    print("PASS: Gradle module dependency direction and layer import checks")
    print(f"PASS: Miuix artifacts share catalog version {version}")
    print("PASS: centralized Miuix OS4 top-bar surface and reviewed expanded-content adapters:")
    print("  direct screen top bars: " + ", ".join(sorted(direct)))
    print("  custom collapsible scaffolds: " + ", ".join(sorted(custom)))
    print("  OS4 GlassTopAppBar owner: ui/component/MarketScaffold.kt")
    print(f"  composite screen findings: {sum(len(items) for items in composite_controls.values())}")


if __name__ == "__main__":
    main()
