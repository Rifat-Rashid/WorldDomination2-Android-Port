#!/usr/bin/env python3
"""Closed Android instrumentation class inventory and shard artifact audit."""

from __future__ import annotations

import argparse
import json
import re
import struct
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from verify_junit_results import verify as verify_junit_results


MANIFEST = Path(__file__).with_name("native_test_groups.json")
EVIDENCE = {"beta-ui-evidence", "propaganda-evidence"}
CLASS = re.compile(r"com\.example\.worlddomination\.[A-Za-z][A-Za-z0-9_.]*InstrumentedTest")
BETA_PRODUCERS = {
    "com.example.worlddomination.game.rendering.StockControlsInstrumentedTest",
    "com.example.worlddomination.game.assets.EarlySetupPortraitsInstrumentedTest",
    "com.example.worlddomination.game.rendering.SourceAirfieldDefenseRenderingInstrumentedTest",
}
SAFE_AREA = "com.example.worlddomination.game.rendering.SafeAreaViewportInstrumentedTest"
SAFE_AREA_EVIDENCE = {"safe-area-setup-800x600.png", "safe-area-game-2424x1080.png"}
PROPAGANDA = "com.example.worlddomination.game.ui.PropagandaUiInstrumentedTest"
PROPAGANDA_CITIES = "com.example.worlddomination.game.rendering.SourcePropagandaCityInstrumentedTest"
PROPAGANDA_CITY_EVIDENCE = {
    f"source-propaganda-city-{city}-{phase}.png"
    for city in (1, 4)
    for phase in ("reveal", "resized")
}
ACTION_MENUS = "com.example.worlddomination.game.rendering.SourceActionMenusInstrumentedTest"
ACTION_MENUS_EVIDENCE = {
    "source-diplomacy-zero-budget.png", "source-spy-warning-text.png",
    "pending-diplomacy-offer-1.png", "pending-diplomacy-offer-2.png",
    "pending-diplomacy-after-turn-2.png", "pending-diplomacy-after-turn-3.png",
    "source-direct-attack-targeting.png", "source-spy-targeting.png",
    "source-prepared-attack-targeting.png", "source-ship-targeting-with-orders.png",
    "source-prepared-bioload-confirmation.png", "source-defense-antiRocket.png",
    "source-defense-antiRocket-wrong-equipment.png",
    "source-propaganda-strength-0.png", "source-propaganda-strength-65.png",
    "source-propaganda-strength-100.png",
    "source-propaganda-target-after-drag.png",
    "nav-resources-entry.png", "nav-production-entry.png", "nav-research-entry.png",
    "nav-mass_media-entry.png", "nav-attack-entry.png", "nav-prepared_attack-entry.png",
    "nav-defense-entry.png", "nav-propaganda-entry.png", "nav-diplomacy-entry.png",
    "nav-defense-map.png", "nav-mass_media-map.png",
}
DIPLOMACY_RESULTS = "com.example.worlddomination.game.rendering.HumanDiplomacyResponseInstrumentedTest"
DIPLOMACY_RESULTS_EVIDENCE = {
    "source-diplomacy-demand-answer-footer.png",
    "source-diplomacy-pending-map.png",
    "source-diplomacy-pending-details.png",
}
PREPARED_SHIP_TUBE_EVIDENCE = {"source-ship-tube-reselected.png"}
SPY_REPORT = (
    "com.example.worlddomination.game.rendering.SourceActionInstructionsInstrumentedTest")
SPY_REPORT_EVIDENCE = {"source-spy-money-only-result.png", "source-spy-money-only-research.png"}
NEGATIVE_BUDGET_EVIDENCE = {
    "source-negative-budget-resources.png", "source-negative-budget-queued-free-actions.png",
    "source-negative-budget-settled-report.png",
}
PROPAGANDA_REPORT = SPY_REPORT
PROPAGANDA_REPORT_EVIDENCE = {"source-propaganda-gain-footer.png", "source-propaganda-zero-footer.png"}
CARRIER_REPORT = SPY_REPORT
CARRIER_REPORT_EVIDENCE = {"source-prepared-defense-result-footer.png"}
MIXED_ACTION_REPORT = SPY_REPORT
MIXED_ACTION_REPORT_EVIDENCE = {"source-mixed-footer-propaganda-first.png", "source-mixed-footer-spy-first.png"}
PLANNING_REPORT = "com.example.worlddomination.game.rendering.ActionSlotsInstrumentedTest"
PLANNING_REPORT_EVIDENCE = {"source-turn-report-settled.png", "source-turn-report-orders-queued.png"}
STOCK_CONTROLS = "com.example.worlddomination.game.rendering.StockControlsInstrumentedTest"
LEGAL_TERMINAL = "com.example.worlddomination.game.rendering.SourceLegalTerminalPlaybackInstrumentedTest"
LEGAL_TERMINAL_EVIDENCE = {
    f"legal-terminal-{outcome}-{phase}.png"
    for outcome in ("victory", "defeat")
    for phase in ("terminal-battle", "hud-handoff", "intro", "score-complete", "new-game")
}
NATURAL_ROCKET = "com.example.worlddomination.game.rendering.SourceNaturalRocketInstrumentedTest"
NATURAL_ROCKET_EVIDENCE = {
    "source-natural-rocket4-launch-details.png", "source-natural-rocket4-flight.png",
}
PREPARED_STOCK_EVIDENCE = {
    "stock-prepared-launch-accepted.png", "stock-prepared-launch-removed.png"
}
HIDDEN_HELP = "com.example.worlddomination.game.rendering.SourceHiddenHelpInstrumentedTest"
HIDDEN_HELP_EVIDENCE = {
    "hidden-help-unlocked.png", "hidden-help-command.png", "hidden-help-warning.png",
    "hidden-help-long-warning.png", "hidden-battle-creatures.png",
    "hidden-battle-explosions.png", "hidden-battle-canonical-handoff.png",
    "hidden-battle-combined-first.png", "hidden-battle-combined-cleanup.png",
}
HIDDEN_TYPOGRAPHY = "com.example.worlddomination.game.rendering.SourceHiddenHelpTypographyInstrumentedTest"
HIDDEN_CONTEXT = "com.example.worlddomination.game.rendering.SourceHiddenHelpContextRecoveryInstrumentedTest"
HIDDEN_OUTCOME = "com.example.worlddomination.game.rendering.SourceHiddenOutcomeInstrumentedTest"
HIDDEN_CONTEXT_EVIDENCE = {
    "hidden-help-context-before.png", "hidden-help-context-first-resumed.png",
}
TITLE_MENU = "com.example.worlddomination.game.rendering.TitleMenuInstrumentedTest"
TITLE_MENU_EVIDENCE = {
    "title-menu-empty.png", "title-menu-continue.png",
    "title-slot-picker-empty.png", "title-slot-picker-mixed.png",
}
SETTINGS = "com.example.worlddomination.game.rendering.SettingsSaveLoadInstrumentedTest"
SETTINGS_EVIDENCE = {
    "settings-save-load-menu.png",
    "settings-save-load-confirm.png",
    "settings-save-empty-slot.png",
    "settings-overwrite-occupied-slot.png",
}
FULL_HUD = "com.example.worlddomination.game.rendering.FullHudSourceComparisonInstrumentedTest"
FULL_HUD_EVIDENCE = {
    f"{prefix}-{state}-{size}.png"
    for prefix in ("full-hud", "full-hud-source")
    for state in ("initial", "resources-help")
    for size in ("800x600", "1194x552")
}
HIDDEN_TYPOGRAPHY_EVIDENCE = {
    f"hidden-typography-{field}-{variant}.png"
    for field in ("trump-blurred", "bush-blurred", "2dawgz-warning-body", "fc1-warning-body")
    for variant in ("expected", "actual", "wrong-arial")
}
HELP = "com.example.worlddomination.game.rendering.SourceHelpInstrumentedTest"
HELP_EVIDENCE = {"source-help-live-overview.png"} | {
    f"source-help-{page}-{size}-{variant}.png"
    for page in ("help_index", "help_interface", "help_production", "help_diplomacy")
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected", "stretched")
}


SETUP_PANELS = "com.example.worlddomination.game.rendering.SourceSetupPanelsInstrumentedTest"
SETUP_BUTTONS = "com.example.worlddomination.game.rendering.SourceSetupButtonsInstrumentedTest"
SETUP_BUTTONS_EVIDENCE = {
    f"source-setup-buttons-{size}-{variant}.png"
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected", "wrong")
}
SETUP_CAROUSEL = "com.example.worlddomination.game.rendering.SourceSetupCarouselInstrumentedTest"
SETUP_CAROUSEL_EVIDENCE = {
    f"source-setup-carousel-{size}-{variant}.png"
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected", "wrong")
} | {
    f"source-setup-carousel-responsive-{size}.png"
    for size in ("800x600", "1194x552")
} | {
    f"source-setup-carousel-native-mesh-{variant}.png"
    for variant in ("actual", "expected")
}
SETUP_BUILDINGS = "com.example.worlddomination.game.rendering.SourceSetupBuildingsInstrumentedTest"
SETUP_BUILDINGS_EVIDENCE = {
    f"source-setup-buildings-{size}-{variant}.png"
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected", "wrong")
}
LEADER_MONITORS = "com.example.worlddomination.game.rendering.SetupEnemySelectionInstrumentedTest"
LEADER_MONITOR_EVIDENCE = {
    f"leader-monitor-startup-t{tick:02d}.png" for tick in (8, 9, 33, 44, 45, 57, 69)
} | {"leader-monitor-startup-t44-missing-layer.png"}
SETUP_ENEMIES = "com.example.worlddomination.game.rendering.SourceSetupEnemyArtInstrumentedTest"
SETUP_ENEMIES_EVIDENCE = {
    f"source-enemy-wells-{width}-{variant}.png"
    for width in (800, 1194)
    for variant in ("actual", "expected", "wrong")
} | {
    f"source-selected-{width}-{count}-{variant}.png"
    for width in (800, 1194)
    for count in range(5)
    for variant in ("actual", "expected")
} | {
    f"source-selected-{width}-{count}-{variant}.png"
    for width in (800, 1194)
    for count in range(1, 5)
    for variant in ("shifted", "opaque")
}
SETUP_COLORS = "com.example.worlddomination.game.rendering.SourceSetupColorsInstrumentedTest"
SETUP_COLORS_EVIDENCE = {
    f"source-setup-colors-{size}-{variant}.png"
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected")
}
SETUP_LAYOUT = "com.example.worlddomination.game.rendering.SetupPanelLayoutInstrumentedTest"
SETUP_PANELS_EVIDENCE = {
    f"source-setup-panels-{size}{variant}.png"
    for size in ("square", "wide")
    for variant in ("", "-expected", "-stretched")
}
SETUP_LAYOUT_EVIDENCE = {
    f"source-setup-full-{size}-{state}.png"
    for size in ("800x600", "1194x552")
    for state in ("disabled", "enabled", "leader-name")
}
NAVIGATION_PANEL = (
    "com.example.worlddomination.game.rendering.SourceNavigationPanelInstrumentedTest")
NAVIGATION_PANEL_EVIDENCE = {
    f"source-navigation-panel-native-{variant}.png"
    for variant in ("actual", "expected", "missing-art")
} | {
    f"source-navigation-panel-responsive-{size}.png"
    for size in ("800x600", "1194x552")
} | {"source-navigation-panel-world.png",
     "source-navigation-panel-world-missing.png"}
INFORMATION_PANEL = (
    "com.example.worlddomination.game.rendering.SourceInformationPanelInstrumentedTest")
INFORMATION_PANEL_EVIDENCE = {
    f"source-information-panel-native-{variant}.png"
    for variant in ("actual", "expected", "missing-art")
} | {
    f"source-information-panel-responsive-{size}.png"
    for size in ("800x600", "1194x552")
} | {
    f"source-information-panel-text-bars-{size}-{amount}.png"
    for size in ("800x600", "1194x552")
    for amount in ("normal", "wide")
} | {"source-information-panel-world.png",
     "source-information-panel-world-missing.png"}
STATISTIC_BARS = (
    "com.example.worlddomination.game.rendering.SourceStatisticBarInstrumentedTest")
STATISTIC_BARS_EVIDENCE = {
    "source-statistic-bars-actual.png",
    "source-statistic-bars-expected.png",
    "source-statistic-bars-eight-band.png",
}
EQUIPMENT_CARDS = (
    "com.example.worlddomination.game.rendering.SourceEquipmentCardsInstrumentedTest")
EQUIPMENT_CARDS_EVIDENCE = {
    f"source-equipment-cards-{variant}.png"
    for variant in ("actual", "expected", "wrong-band", "missing-art",
                    "world-top", "world-bottom", "world-missing",
                    "resized", "source-corners", "split-fasteners")
}
SCORE_PANEL = (
    "com.example.worlddomination.game.rendering.SourceScorePanelInstrumentedTest")
SCORE_PANEL_EVIDENCE = {
    f"source-score-panel-native-{variant}.png"
    for variant in ("actual", "expected", "missing-window", "wrong-dots",
                    "missing-title")
} | {
    f"source-score-panel-responsive-{size}-{value}.png"
    for size in ("800x600", "1194x552") for value in ("zero", "wide")
} | {"source-score-panel-world.png", "source-score-panel-world-missing.png"}


MESSAGE_WHOLE_LINES = "com.example.worlddomination.game.rendering.MessageWholeLineInstrumentedTest"
MESSAGE_WHOLE_LINES_EVIDENCE = {
    f"source-message-whole-lines-{size}-{variant}.png"
    for size in ("800x600", "1194x552")
    for variant in ("actual", "expected", "unrestricted")
} | {
    f"source-turn-footer-{variant}.png"
    for variant in ("welcome", "results", "history-control")
} | {"source-research-result-footer.png"}

PRODUCTION_REPORT = (
    "com.example.worlddomination.game.rendering.SourceProductionSliderBudgetInstrumentedTest")
PRODUCTION_REPORT_EVIDENCE = {"source-production-mixed-stock-report.png",
                              "source-production-mixed-stock-refund.png"}
PRODUCTION_POINTER_EVIDENCE = {"source-production-pointer-routing-settled.png",
                               "source-production-pointer-bounds-selection.png"}


MASS_MEDIA_FIELDS = "com.example.worlddomination.game.rendering.MassMediaValueLayoutInstrumentedTest"
MASS_MEDIA_FIELDS_EVIDENCE = {
    f"source-mass-media-{variant}-{width}.png"
    for variant in ("value", "value-old-control", "wrong-religion",
                    "bhu", "bhu-oracle", "com", "com-oracle", "jew", "jew-oracle", "mus", "mus-oracle")
    for width in (800, 1194)
}

PHONE_PANELS = "com.example.worlddomination.game.rendering.SourcePhonePanelInstrumentedTest"
PHONE_PANELS_EVIDENCE = {
    f"source-phone-panels-{variant}.png"
    for variant in ("actual", "expected", "missing-tile", "square-outline")
} | {
    f"source-phone-panels-{kind}-{size}.png"
    for kind in ("world", "world-missing")
    for size in ("800x600", "1194x552")
}


RESOURCE_MODAL_CONTEXT = (
    "com.example.worlddomination.game.rendering.ResourceModalContextRecoveryInstrumentedTest")
RESOURCE_MODAL_CONTEXT_EVIDENCE = {
    "resource-modal-context-before.png",
    "resource-modal-context-after.png",
}

TECHNOLOGY_FIELDS = "com.example.worlddomination.game.rendering.TechnologyUiInstrumentedTest"
TECHNOLOGY_FIELDS_EVIDENCE = {
    "source-technology-original-empty.png", "source-technology-original-selected.png",
    "source-technology-wrapped-name.png", "source-technology-six-selected.png",
}
RESEARCH_CARD_GESTURE_EVIDENCE = {
    "source-research-card-pressed.png", "source-research-card-after-drag.png",
    "source-research-card-right-edge.png", "source-research-card-locked-press.png",
    "source-research-card-warning-dismissed.png",
}


PHONE_TOOLBAR_AUDIO = "com.example.worlddomination.game.audio.PhoneToolbarAudioInstrumentedTest"
PHONE_TOOLBAR_AUDIO_EVIDENCE = {
    f"phone-toolbar-{variant}.png"
    for variant in ("before", "muted", "restored", "gear", "gear-silhouette")
}

BIOLOGICAL_PLAYBACK = "com.example.worlddomination.game.rendering.SourceBiologicalPlaybackInstrumentedTest"
CONTAMINATION_REPORT_EVIDENCE = {"source-incoming-contamination-footer.png"}
PARKED_SUBMARINE_EVIDENCE = {
    "source-parked-submarines.png", "source-parked-submarines-hidden.png",
}

CONTROL_HAZARDS = "com.example.worlddomination.game.rendering.SourceControlHazardInstrumentedTest"
CONTROL_HAZARDS_EVIDENCE = {"source-control-hazard-phone.png"} | {
    f"source-control-hazard-frame-{frame}.png" for frame in (2, 16, 44)
}

ENDGAME_FAILURE = "com.example.worlddomination.game.rendering.SourceEndgameInstrumentedTest"
ENDGAME_FAILURE_EVIDENCE = {"source-endgame-unsaved-score.png"}
CITY_POPULATION = "com.example.worlddomination.game.rendering.SourceCityPopulationPopupInstrumentedTest"
CITY_POPULATION_EVIDENCE = {"source-city-population-popup-open.png", "source-city-population-popup-cleared.png"}
INFANTRY_CITY_HITS = "com.example.worlddomination.game.rendering.SourceInfantryCityHitInstrumentedTest"
INFANTRY_CITY_HIT_EVIDENCE = {
    f"source-city-hit-{scene}-{variant}.png"
    for scene in ("soldier1-t291", "soldier2-t357")
    for variant in ("actual", "oracle", "without", "battlefield")
}
RIVAL_CEASEFIRE = "com.example.worlddomination.game.rendering.SourceRivalCeasefireInstrumentedTest"
RIVAL_REGARD = "com.example.worlddomination.game.ui.EnemyPortraitDiplomacyInstrumentedTest"
RIVAL_REGARD_EVIDENCE = {"source-rival-regard-hover.png", "source-rival-regard-expired.png"}
RIVAL_CEASEFIRE_EVIDENCE = {"source-rival-ceasefire-peers.png"} | {
    f"source-rival-ceasefire-turn-{turn}.png" for turn in (2, 7, 8)
}


def load_manifest(path: Path = MANIFEST) -> dict:
    data = json.loads(path.read_text(encoding="utf-8"))
    required = data.get("requiredClasses")
    groups = data.get("groups")
    expected_cases = data.get("expectedCases")
    if data.get("version") != 1 or not isinstance(required, list) \
            or not required or not isinstance(groups, list) or len(groups) != 2:
        raise ValueError("Native manifest needs a nonempty inventory in two groups")
    if any(not isinstance(name, str) or CLASS.fullmatch(name) is None for name in required):
        raise ValueError("Invalid required Android test class")
    if len(set(required)) != len(required):
        raise ValueError("Duplicate required Android test class")
    if not isinstance(expected_cases, list) or not expected_cases or any(
            not isinstance(pair, list) or len(pair) != 2
            or not isinstance(pair[0], str) or not isinstance(pair[1], str)
            or not pair[1] for pair in expected_cases):
        raise ValueError("Native manifest needs nonempty (class, method) pairs")
    if len({tuple(pair) for pair in expected_cases}) != len(expected_cases):
        raise ValueError("Duplicate expected Android test case")
    if {pair[0] for pair in expected_cases} != set(required):
        raise ValueError("Expected Android test case classes differ from required inventory")
    selected = []
    ids = set()
    for group in groups:
        if not isinstance(group, dict) or group.get("id") not in {"a", "b"}:
            raise ValueError("Invalid native group id")
        group_id = group["id"]
        if group_id in ids:
            raise ValueError("Duplicate native group id")
        ids.add(group_id)
        classes, evidence = group.get("classes"), group.get("evidence")
        if not isinstance(classes, list) or not classes \
                or any(not isinstance(name, str) for name in classes):
            raise ValueError(f"Empty or invalid classes for group {group_id}")
        if not isinstance(evidence, list) or not evidence \
                or len(set(evidence)) != len(evidence) or not set(evidence) <= EVIDENCE:
            raise ValueError(f"Invalid evidence for group {group_id}")
        if "beta-ui-evidence" not in evidence or not set(classes) & BETA_PRODUCERS:
            raise ValueError(f"Group {group_id} cannot produce required beta evidence")
        if (PROPAGANDA in classes) != ("propaganda-evidence" in evidence):
            raise ValueError("Propaganda evidence must be produced by its selected class")
        selected.extend(classes)
    if ids != {"a", "b"}:
        raise ValueError("Both native groups a and b are required")
    if len(set(selected)) != len(selected):
        raise ValueError("Duplicate selected Android test class")
    if set(selected) != set(required):
        missing = sorted(set(required) - set(selected))
        extra = sorted(set(selected) - set(required))
        raise ValueError(f"Native class inventory mismatch: missing={missing}, extra={extra}")
    if not any("propaganda-evidence" in group["evidence"] for group in groups):
        raise ValueError("Missing propaganda evidence group")
    return data


def group_by_id(manifest: dict, group_id: str) -> dict:
    for group in manifest["groups"]:
        if group["id"] == group_id:
            return group
    raise ValueError(f"Unknown native group {group_id}")


def _artifact_child(root: Path, relative: str) -> Path:
    direct = root / relative
    nested = root / "app/build" / relative
    if direct.exists() and nested.exists():
        raise ValueError(f"Ambiguous artifact path for {relative}")
    return direct if direct.exists() else nested


def _png_header(path: Path) -> None:
    with path.open("rb") as stream:
        header = stream.read(33)
    if len(header) < 33 or header[:8] != b"\x89PNG\r\n\x1a\n" \
            or header[8:16] != b"\x00\x00\x00\rIHDR":
        raise ValueError(f"Invalid PNG header: {path}")
    width, height = struct.unpack(">II", header[16:24])
    if width == 0 or height == 0:
        raise ValueError(f"Invalid PNG dimensions: {path}")


def verify_group_artifact(manifest: dict, group: dict, artifact: Path) -> tuple[int, int, int]:
    results = _artifact_child(artifact, "outputs/androidTest-results/connected/debug")
    if not results.is_dir():
        raise ValueError(f"Missing Android JUnit results: {results}")
    executed, reports = verify_junit_results(results)
    classes = set()
    executed_cases = 0
    actual_cases = set()
    for report in sorted(results.rglob("TEST-*.xml")):
        root = ET.parse(report).getroot()
        for summary in root.iter():
            if summary.tag in {"testsuites", "testsuite"} \
                    and int(summary.get("skipped", "0")) != 0:
                raise ValueError(f"Skipped Android tests in {report}")
        for suite in root.iter("testsuite"):
            if suite.findall("testsuite"):
                continue
            name = suite.get("name")
            cases = suite.findall("testcase")
            if not cases:
                continue
            if name in classes:
                raise ValueError(f"Repeated JUnit class suite: {name}")
            classes.add(name)
            if int(suite.get("skipped", "0")) != 0:
                raise ValueError(f"Skipped Android tests in {report}")
            for case in cases:
                if case.get("classname") != name or case.find("skipped") is not None:
                    raise ValueError(f"Skipped or mismatched Android test case in {report}")
                pair = (name, case.get("name"))
                if not pair[1] or pair in actual_cases:
                    raise ValueError(f"Missing name or duplicate Android test case in {report}")
                actual_cases.add(pair)
                executed_cases += 1
    if classes != set(group["classes"]):
        raise ValueError(f"Group {group['id']} JUnit class mismatch: "
                         f"missing={sorted(set(group['classes']) - classes)}, "
                         f"extra={sorted(classes - set(group['classes']))}")
    if executed_cases != executed:
        raise ValueError("Android executed case count differs from JUnit report")
    expected = {tuple(pair) for pair in manifest["expectedCases"]
                if pair[0] in set(group["classes"])}
    if actual_cases != expected:
        raise ValueError(f"Group {group['id']} JUnit method mismatch: "
                         f"missing={sorted(expected - actual_cases)}, "
                         f"extra={sorted(actual_cases - expected)}")
    png_count = 0
    for evidence in group["evidence"]:
        folder = _artifact_child(artifact, f"reports/androidTests/{evidence}")
        if not folder.is_dir():
            raise ValueError(f"Missing required evidence folder: {folder}")
        images = sorted(folder.rglob("*.png"))
        if not images:
            raise ValueError(f"Empty required evidence folder: {folder}")
        for image in images:
            _png_header(image)
        if evidence == "beta-ui-evidence":
            names = {image.name for image in images}
            for selected_class, required, label in (
                    (ACTION_MENUS, ACTION_MENUS_EVIDENCE, "source action menus"),
                    (DIPLOMACY_RESULTS, DIPLOMACY_RESULTS_EVIDENCE, "diplomacy result"),
                    (SPY_REPORT, SPY_REPORT_EVIDENCE, "spy result"),
                    (SPY_REPORT, NEGATIVE_BUDGET_EVIDENCE, "negative-budget free actions"),
                    (PROPAGANDA_REPORT, PROPAGANDA_REPORT_EVIDENCE, "propaganda results"),
                    (CARRIER_REPORT, CARRIER_REPORT_EVIDENCE, "prepared defense result"),
                    (MIXED_ACTION_REPORT, MIXED_ACTION_REPORT_EVIDENCE, "mixed action results"),
                    (PLANNING_REPORT, PLANNING_REPORT_EVIDENCE, "report during order planning"),
                    (ACTION_MENUS, PREPARED_SHIP_TUBE_EVIDENCE, "prepared ship tube reselection"),
                    (STOCK_CONTROLS, PREPARED_STOCK_EVIDENCE, "prepared stock counts"),
                    (LEGAL_TERMINAL, LEGAL_TERMINAL_EVIDENCE, "legal terminal playback"),
                    (NATURAL_ROCKET, NATURAL_ROCKET_EVIDENCE, "natural Rocket 4 launch"),
                    (HELP, HELP_EVIDENCE, "Help"),
                    (HIDDEN_HELP, HIDDEN_HELP_EVIDENCE, "hidden Help"),
                    (HIDDEN_TYPOGRAPHY, HIDDEN_TYPOGRAPHY_EVIDENCE, "hidden Help typography"),
                    (HIDDEN_CONTEXT, HIDDEN_CONTEXT_EVIDENCE, "hidden Help context recovery"),
                    (PROPAGANDA_CITIES, PROPAGANDA_CITY_EVIDENCE, "Propaganda city resize"),
                    (FULL_HUD, FULL_HUD_EVIDENCE, "full HUD source comparison"),
                    (TITLE_MENU, TITLE_MENU_EVIDENCE, "animated title menu"),
                    (SETTINGS, SETTINGS_EVIDENCE, "settings save and load"),
                    (SETUP_PANELS, SETUP_PANELS_EVIDENCE, "setup panels"),
                    (SETUP_LAYOUT, SETUP_LAYOUT_EVIDENCE, "setup layout"),
                    (SETUP_COLORS, SETUP_COLORS_EVIDENCE, "setup colors"),
                    (SETUP_BUTTONS, SETUP_BUTTONS_EVIDENCE, "setup buttons"),
                    (SETUP_CAROUSEL, SETUP_CAROUSEL_EVIDENCE, "setup carousel"),
                    (SETUP_BUILDINGS, SETUP_BUILDINGS_EVIDENCE, "setup buildings"),
                    (SETUP_ENEMIES, SETUP_ENEMIES_EVIDENCE, "setup enemies"),
                    (LEADER_MONITORS, LEADER_MONITOR_EVIDENCE, "leader monitor startup"),
                    (NAVIGATION_PANEL, NAVIGATION_PANEL_EVIDENCE, "navigation panel"),
                    (INFORMATION_PANEL, INFORMATION_PANEL_EVIDENCE, "information panel"),
                    (STATISTIC_BARS, STATISTIC_BARS_EVIDENCE, "statistic bars"),
                    (EQUIPMENT_CARDS, EQUIPMENT_CARDS_EVIDENCE, "equipment cards"),
                    (SCORE_PANEL, SCORE_PANEL_EVIDENCE, "score panel"),
                    (MASS_MEDIA_FIELDS, MASS_MEDIA_FIELDS_EVIDENCE, "Mass Media source fields"),
                    (PRODUCTION_REPORT, PRODUCTION_REPORT_EVIDENCE, "production reports"),
                    (PRODUCTION_REPORT, PRODUCTION_POINTER_EVIDENCE, "production slider gestures"),
                    (PHONE_TOOLBAR_AUDIO, PHONE_TOOLBAR_AUDIO_EVIDENCE, "phone toolbar audio"),
                    (MESSAGE_WHOLE_LINES, MESSAGE_WHOLE_LINES_EVIDENCE, "message whole lines"),
                    (PHONE_PANELS, PHONE_PANELS_EVIDENCE, "phone panels"),
                    (SAFE_AREA, SAFE_AREA_EVIDENCE, "safe area viewport"),
                    (RESOURCE_MODAL_CONTEXT, RESOURCE_MODAL_CONTEXT_EVIDENCE,
                     "resource modal context recovery"),
                    (TECHNOLOGY_FIELDS, TECHNOLOGY_FIELDS_EVIDENCE, "technology fields"),
                    (TECHNOLOGY_FIELDS, RESEARCH_CARD_GESTURE_EVIDENCE, "research card gestures"),
                    (BIOLOGICAL_PLAYBACK, CONTAMINATION_REPORT_EVIDENCE, "contamination report"),
                    (BIOLOGICAL_PLAYBACK, PARKED_SUBMARINE_EVIDENCE, "parked submarine composition"),
                    (CONTROL_HAZARDS, CONTROL_HAZARDS_EVIDENCE, "control hazard"),
                    (ENDGAME_FAILURE, ENDGAME_FAILURE_EVIDENCE, "unsaved score"),
                    (CITY_POPULATION, CITY_POPULATION_EVIDENCE, "city population"),
                    (INFANTRY_CITY_HITS, INFANTRY_CITY_HIT_EVIDENCE, "infantry city hit"),
                    (RIVAL_CEASEFIRE, RIVAL_CEASEFIRE_EVIDENCE, "rival ceasefire"),
                    (RIVAL_REGARD, RIVAL_REGARD_EVIDENCE, "rival regard")):
                if selected_class in group["classes"]:
                    missing = required - names
                    if missing:
                        raise ValueError(f"Missing required {label} screenshots: {sorted(missing)}")
        png_count += len(images)
    return executed, reports, png_count


def verify_artifacts(manifest: dict, directory: Path) -> dict:
    expected_directories = {"android-native-a-results", "android-native-b-results"}
    found_directories = {path.name for path in directory.glob("android-native-*-results")}
    if found_directories != expected_directories:
        raise ValueError(f"Native artifact directory set mismatch: "
                         f"missing={sorted(expected_directories - found_directories)}, "
                         f"extra={sorted(found_directories - expected_directories)}")
    results = {}
    png_names = set()
    for group_id in ("a", "b"):
        group = group_by_id(manifest, group_id)
        artifact = directory / f"android-native-{group_id}-results"
        if not artifact.is_dir():
            raise ValueError(f"Missing group artifact: {artifact}")
        executed, reports, images = verify_group_artifact(manifest, group, artifact)
        for evidence in group["evidence"]:
            folder = _artifact_child(artifact, f"reports/androidTests/{evidence}")
            for path in folder.rglob("*.png"):
                if path.name in png_names:
                    raise ValueError(f"Duplicate native PNG basename across shards: {path.name}")
                png_names.add(path.name)
        results[group_id] = {"classes": len(group["classes"]),
                             "executed": executed, "reports": reports,
                             "requiredPngs": images}
    if sum(row["classes"] for row in results.values()) != len(manifest["requiredClasses"]):
        raise ValueError("Combined native group class count is incomplete")
    return results


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=MANIFEST)
    parser.add_argument("--group", choices=("a", "b"))
    parser.add_argument("--github-output", type=Path)
    parser.add_argument("--artifacts", type=Path)
    args = parser.parse_args(argv)
    try:
        manifest = load_manifest(args.manifest)
        if args.group is not None:
            group = group_by_id(manifest, args.group)
            classes = ",".join(group["classes"])
            evidence = " ".join(group["evidence"])
            if args.github_output is not None:
                with args.github_output.open("a", encoding="utf-8") as output:
                    output.write(f"classes={classes}\nevidence={evidence}\n")
            else:
                print(classes)
                print(evidence)
        if args.artifacts is not None:
            print(json.dumps(verify_artifacts(manifest, args.artifacts), sort_keys=True))
    except (ValueError, OSError, ET.ParseError, json.JSONDecodeError) as error:
        print(str(error), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
