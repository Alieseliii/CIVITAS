package civitas;

import civitas.engine.Simulation;
import civitas.engine.SimulationEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import civitas.service.SaveService;
import civitas.service.CatalogLoader;
import civitas.model.Scenario;
import java.nio.file.Files;

import static civitas.model.GroupId.WORKERS;
import static civitas.model.Metric.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {
    private String testDatabase;

    private SaveService testSaves(Path directory) {
        String port = System.getenv("CIVITAS_TEST_MYSQL_PORT");
        org.junit.jupiter.api.Assumptions.assumeTrue(port != null, "需配置独立的 MySQL 测试实例");
        if (testDatabase == null) {
            testDatabase = "civitas_test_" + java.util.UUID.randomUUID().toString().replace("-", "");
        }
        return new SaveService(directory, "127.0.0.1", port, "root",
                System.getenv("CIVITAS_TEST_MYSQL_PASSWORD"), testDatabase);
    }

    @org.junit.jupiter.api.AfterEach
    void cleanTestDatabase() throws Exception {
        if (testDatabase == null) return;
        String url = "jdbc:mysql://127.0.0.1:" + System.getenv("CIVITAS_TEST_MYSQL_PORT") + "/?sslMode=REQUIRED";
        try (var connection = java.sql.DriverManager.getConnection(url, "root",
                System.getenv("CIVITAS_TEST_MYSQL_PASSWORD"));
             var statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS `" + testDatabase + "`");
        }
    }
    @Test
    void manageNamedSavesWithoutChangingSimulation(@TempDir Path directory) throws Exception {
        var saves = testSaves(directory);
        var game = new SimulationEngine(6);
        game.endQuarter();
        var file = saves.save(game, "维修前");
        var other = saves.save(game, "备用");
        assertEquals(2, saves.list().size());
        saves.rename(file, "港口故障");
        var entry = saves.list().stream().filter(s -> s.id().equals(file)).findFirst().orElseThrow();
        assertEquals("港口故障", entry.name());
        assertEquals(1, entry.completedQuarters());
        assertEquals(game.trigger(2), saves.load(file).trigger(2));
        assertThrows(java.io.IOException.class, () -> saves.rename(file, "  "));
        saves.delete(file);
        assertThrows(java.io.IOException.class, () -> saves.load(file));
        assertEquals(other, testSaves(directory).list().getFirst().id());
        assertThrows(java.io.IOException.class, () -> saves.delete(file));
    }

    @Test
    void damagedFileDoesNotHideLegacySave(@TempDir Path directory) throws Exception {
        var saves = testSaves(directory);
        var old = directory.resolve("old.json");
        Files.writeString(old, """
                {"version":1,"seed":6,"actions":[{"id":"END","optionId":null}]}
                """);
        Files.writeString(directory.resolve("broken.json"), "{");
        assertEquals(1, saves.list().size());
        var id = saves.list().getFirst().id();
        saves.rename(id, "旧档");
        var reopened = testSaves(directory);
        assertEquals("旧档", reopened.list().getFirst().name());
        assertEquals("E01", reopened.load(id).event().id());
        assertEquals(1, reopened.load(id).catalogVersion());
        reopened.delete(id);
        assertTrue(testSaves(directory).list().isEmpty());
        assertTrue(Files.exists(old));
    }

    @Test
    void triggerRecordsOriginalDrawAndSurvivesReplay(@TempDir Path directory) throws Exception {
        var game = new SimulationEngine(6);
        var first = game.trigger(1);
        assertNull(first.event());
        assertEquals(40, first.totalWeight());
        assertEquals(37, first.draw());
        assertTrue(first.candidates().getLast().contains(first.draw()));
        game.endQuarter();
        var second = game.trigger(2);
        assertEquals("E01", second.event().id());
        assertEquals(1, second.candidates().stream().filter(c -> c.contains(second.draw())).count());
        game.choose("E01", "REPAIR");
        game.endQuarter();
        assertTrue(game.trigger(3).reason().contains("紧急维修"));
        var saves = testSaves(directory);
        var loaded = saves.load(saves.save(game));
        for (int q = 1; q <= 3; q++) {
            assertEquals(game.trigger(q), loaded.trigger(q));
        }
        assertEquals(civitas.model.EventTrigger.Kind.TIMED,
                new SimulationEngine(6, Scenario.HIGHLAND).trigger(1).kind());
    }

    @Test
    void expandedCatalogAndStartingConditions() {
        var catalog = CatalogLoader.load(CatalogLoader.CURRENT_VERSION);
        assertEquals(28, catalog.policies().size());
        assertEquals(44, catalog.events().size());
        assertEquals(7, catalog.policies().stream().map(p -> p.domain()).distinct().count());
        var mountain = new SimulationEngine(6, Scenario.HIGHLAND);
        var port = new SimulationEngine(6, Scenario.ESTUARY);
        assertEquals(12, mountain.current().value(UNEMPLOYMENT));
        assertEquals(210, port.current().value(DEBT));
        assertEquals("E13", mountain.event().id());
        assertEquals("E15", port.event().id());
        assertNotEquals(mountain.current().value(SUPPORT), port.current().value(SUPPORT));
        mountain.choose("E13", "A");
        mountain.endQuarter();
        assertEquals("E14", mountain.event().id());
        port.choose("E15", "A");
        port.endQuarter();
        assertEquals("E16", port.event().id());
    }

    @Test
    void previousSaveKeepsOriginalEventPool(@TempDir Path directory) throws Exception {
        var file = directory.resolve("old.json");
        Files.writeString(file, """
                {"version":1,"seed":6,"actions":[{"id":"END","optionId":null}]}
                """);
        var saves = testSaves(directory);
        var game = saves.load(saves.list().getFirst().id());
        assertEquals(Scenario.BAY, game.scenario());
        assertEquals(8, game.policies().size());
        assertEquals("E01", game.event().id());
        game.choose("E01", "REPAIR");
        game.endQuarter();
        assertEquals("E02", saves.load(saves.save(game)).event().id());
    }

    @Test
    void allScenariosCanFinishAndRestoreMidQuarter(@TempDir Path directory) throws Exception {
        var saves = testSaves(directory);
        for (var country : Scenario.values()) {
            var game = new SimulationEngine(6, country);
            game.adopt("P25");
            var loaded = saves.load(saves.save(game));
            assertEquals(country, loaded.scenario());
            assertEquals(game.current(), loaded.current());
            assertEquals(game.event(), loaded.event());
            for (int q = 1; q <= Simulation.TERM; q++) {
                if (game.event() != null) {
                    var event = game.event();
                    var option = event.options().getLast();
                    game.choose(event.id(), option.id());
                    loaded.choose(event.id(), option.id());
                }
                assertEquals(game.endQuarter(), loaded.endQuarter());
                assertEquals(game.event(), loaded.event());
            }
        }
    }

    @Test
    void activeIndustrialExpansionBlocksEmissionLimits() {
        var game = new SimulationEngine();
        game.adopt("P11");
        assertThrows(IllegalStateException.class, () -> game.adopt("P20"));
        assertEquals(111, game.current().value(TREASURY));
        assertEquals(0, game.endQuarter().budget().upkeep().doubleValue());
        game.choose("E01", "WAIT");
        assertEquals(1, game.endQuarter().budget().upkeep().doubleValue());
    }

    @Test
    void policyLimitsAndQuarterlyCost() {
        var game = new SimulationEngine();
        game.adopt("P01");
        assertThrows(IllegalStateException.class, () -> game.adopt("P04"));
        game.adopt("P02");
        assertThrows(IllegalStateException.class, () -> game.adopt("P03"));
        assertEquals(114, game.current().value(TREASURY));
        var result = game.endQuarter();
        assertEquals(6, result.budget().decisionCost().doubleValue());
        assertEquals(1, result.budget().upkeep().doubleValue());
        assertEquals(7.5, result.value(UNEMPLOYMENT));
        assertEquals(18, result.value(TAX_RATE));
    }

    @Test
    void portDecisionChangesNextEvent() {
        var repaired = new SimulationEngine(7);
        var deferred = new SimulationEngine(7);
        assertEquals("E01", repaired.event().id());
        repaired.choose("E01", "REPAIR");
        assertThrows(IllegalStateException.class, () -> repaired.choose("E01", "WAIT"));
        deferred.choose("E01", "WAIT");
        repaired.endQuarter();
        deferred.endQuarter();
        assertEquals("E02", repaired.event().id());
        assertTrue(deferred.event() == null || !deferred.event().id().equals("E02"));
        assertEquals(5, repaired.history().getLast().budget().decisionCost().doubleValue());
    }

    @Test
    void saveRestoresPendingEventAndDelayedPolicy(@TempDir Path directory) throws Exception {
        var game = new SimulationEngine(7);
        game.adopt("P03");
        game.choose("E01", "REPAIR");
        assertEquals(17, game.decisionCost().doubleValue());
        assertEquals(0, game.expectedUpkeep().doubleValue());
        game.endQuarter();
        var saves = testSaves(directory);
        var loaded = saves.load(saves.save(game));
        assertEquals(game.event(), loaded.event());
        assertEquals(game.history(), loaded.history());
        for (int q = 2; q <= 16; q++) {
            if (game.event() != null) {
                var event = game.event();
                var option = event.options().getLast();
                game.choose(event.id(), option.id());
                loaded.choose(event.id(), option.id());
            }
            var forecast = game.expectedUpkeep();
            var result = game.endQuarter();
            assertEquals(forecast, result.budget().upkeep());
            assertEquals(0, game.decisionCost().doubleValue());
            assertEquals(result, loaded.endQuarter());
            assertEquals(q >= 3 && q <= 6 ? 2 : 0, result.budget().upkeep().doubleValue());
            if (q == 3) {
                assertTrue(result.value(HEALTH) > 63);
            }
        }
    }

    @Test
    void firstQuarterMatchesDesign() {
        var simulation = new SimulationEngine();
        var result = simulation.endQuarter();
        assertEquals(40.48, result.budget().revenue().doubleValue());
        assertEquals(33.80, result.budget().spending().doubleValue());
        assertEquals(6.67, result.budget().repaid().doubleValue());
        assertEquals(120.01, result.value(TREASURY));
        assertEquals(73.33, result.value(DEBT));
        assertEquals(55.15, result.value(ECONOMY));
        assertEquals(7.90, result.value(UNEMPLOYMENT));
        assertEquals(1001, result.value(POPULATION));
        assertEquals(61.90, result.value(ENVIRONMENT));
        assertEquals(54.85, result.value(INFRASTRUCTURE));
        assertEquals(57.95, result.value(EDUCATION));
        assertEquals(60.05, result.groups().get(WORKERS));
        assertEquals(60.02, result.value(SUPPORT));
        assertEquals(65.02, result.value(STABILITY));
    }

    @Test
    void historyIsIsolatedAndTermIsFinite() {
        var simulation = new SimulationEngine();
        var initial = simulation.history().getFirst();
        for (int q = 1; q <= Simulation.TERM; q++) {
            if (simulation.event() != null) {
                var event = simulation.event();
                simulation.choose(event.id(), event.options().getLast().id());
            }
            var result = simulation.endQuarter();
            assertEquals(q, result.quarter());
            assertTrue(result.value(TREASURY) >= 0);
            assertTrue(result.value(DEBT) >= 0);
        }
        assertEquals(17, simulation.history().size());
        assertEquals(120, initial.value(TREASURY));
        assertEquals(55, initial.value(ECONOMY));
        assertThrows(UnsupportedOperationException.class, () -> initial.indicators().clear());
        assertThrows(IllegalStateException.class, simulation::endQuarter);
    }
}
