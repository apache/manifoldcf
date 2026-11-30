/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.manifoldcf.springboot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.logging.LogEntry;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.logging.LoggingPreferences;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * Full headless-browser end-to-end test suite for the Modern Admin Console ({@code /ui/})
 * powered by Selenium 4.54.0 (ChromeDriver + Selenium Manager).
 *
 * <p>Exercises the real rendered HTML/CSS/ES-module UI via actual browser clicks and typing:
 * login page with official logo &amp; error validation, creating all 7 connector/resource types
 * through the tabbed modals (including native connector UI panels and live "Test All Status"),
 * building a multi-stage job (Repository &rarr; Transformation &rarr; Output) and verifying pipeline
 * flow ordering, native FileConnector Paths tab submission, live crawl execution, all 6 Status &amp;
 * History reports with SVG charts, multi-select pickers, time presets, and CSV/JSON export,
 * GitOps visual diff cards, global Cmd+K entity search, Live Activity Tail drawer, i18n locale
 * switching, collapsible sidebar rail, theme toggle, clean resource teardown, and sign-out.
 *
 * <p>Run against a live Spring Boot WAR instance:
 * <pre>
 * mvn -pl framework/spring-boot-app test \
 *   -Dtest=ModernAdminUiBrowserEndToEndTest \
 *   -Dmcf.ui.browserE2E=true \
 *   -Dmcf.ui.baseUrl=http://localhost:8345
 * </pre>
 */
@EnabledIfSystemProperty(named = "mcf.ui.browserE2E", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ModernAdminUiBrowserEndToEndTest {

  private static String baseUrl;
  private static String username;
  private static String password;

  private static WebDriver driver;
  private static WebDriverWait wait;
  private static JavascriptExecutor js;

  private static Path crawlDir;
  private static String suffix;
  private static String authGroupName;
  private static String mappingName;
  private static String authorityName;
  private static String transformName;
  private static String outputName;
  private static String notificationName;
  private static String repoName;
  private static String jobDescription;

  @BeforeAll
  static void setUp() throws Exception {
    baseUrl = System.getProperty("mcf.ui.baseUrl", "http://localhost:8345").replaceAll("/+$", "");
    username = System.getProperty("mcf.ui.username", "admin");
    password = System.getProperty("mcf.ui.password", "admin");

    suffix = UUID.randomUUID().toString().substring(0, 6);
    authGroupName = "UI Group " + suffix;
    mappingName = "UI Mapping " + suffix;
    authorityName = "UI Auth " + suffix;
    transformName = "UI Transform " + suffix;
    outputName = "UI Output " + suffix;
    notificationName = "UI Notify " + suffix;
    repoName = "UI FS v1.0 " + suffix;
    jobDescription = "UI E2E Crawl " + suffix;

    crawlDir = Files.createTempDirectory("mcf-ui-selenium-e2e-");
    Files.writeString(crawlDir.resolve("alpha.txt"), "Apache ManifoldCF Selenium 4 Browser E2E Test Document Alpha");
    Files.writeString(crawlDir.resolve("beta.md"), "# Beta Document\nVerified via Selenium 4.54.0 headless Chrome.");

    final ChromeOptions options = new ChromeOptions();
    options.addArguments(
        "--headless=new",
        "--window-size=1440,960",
        "--no-sandbox",
        "--disable-dev-shm-usage");
    final LoggingPreferences logPrefs = new LoggingPreferences();
    logPrefs.enable(LogType.BROWSER, Level.SEVERE);
    options.setCapability("goog:loggingPrefs", logPrefs);

    driver = new ChromeDriver(options);
    wait = new WebDriverWait(driver, Duration.ofSeconds(20));
    js = (JavascriptExecutor) driver;
  }

  @AfterAll
  static void tearDown() throws Exception {
    if (driver != null) {
      driver.quit();
    }
    if (crawlDir != null && Files.exists(crawlDir)) {
      Files.deleteIfExists(crawlDir.resolve("alpha.txt"));
      Files.deleteIfExists(crawlDir.resolve("beta.md"));
      Files.deleteIfExists(crawlDir);
    }
  }

  @Test
  @Order(1)
  void loginPageDisplaysOfficialLogoValidatesCredentialsAndAuthenticates() {
    // 1. Visiting /ui/ unauthenticated redirects straight to /ui/login.html
    driver.get(baseUrl + "/ui/");
    wait.until(ExpectedConditions.urlContains("/ui/login.html"));

    // 2. Verify geometric MCF brand mark renders cleanly on login page
    final WebElement logo = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("img.login-brand-mark-img")));
    assertTrue(Boolean.TRUE.equals(js.executeScript(
        "return arguments[0].complete && arguments[0].naturalWidth > 0 && arguments[0].naturalHeight > 0;", logo)),
        "Brand mark /ui/brand-mark.svg should load cleanly on login page");

    // 3. Verify live health pill shows UP and non-unknown version
    wait.until(d -> d.findElement(By.id("login-health-pill")).getText().contains("UP"));
    final String healthText = driver.findElement(By.id("login-health-pill")).getText();
    assertFalse(healthText.toLowerCase().contains("unknown version"), "Health pill must not show unknown version: " + healthText);

    // 4. Verify Show/Hide password toggle updates input type and aria-pressed
    driver.findElement(By.id("login-password")).sendKeys("secret123");
    driver.findElement(By.id("toggle-password")).click();
    assertEquals("text", driver.findElement(By.id("login-password")).getAttribute("type"));
    assertEquals("true", driver.findElement(By.id("toggle-password")).getAttribute("aria-pressed"));
    driver.findElement(By.id("toggle-password")).click();
    assertEquals("password", driver.findElement(By.id("login-password")).getAttribute("type"));

    // 5. Verify theme toggle updates <meta name="color-scheme">
    final String initialMeta = driver.findElement(By.cssSelector("meta[name='color-scheme']")).getAttribute("content");
    driver.findElement(By.id("btn-theme-toggle")).click();
    final String toggledMeta = driver.findElement(By.cssSelector("meta[name='color-scheme']")).getAttribute("content");
    assertFalse(toggledMeta.equals(initialMeta), "Theme toggle must update color-scheme meta");
    driver.findElement(By.id("btn-theme-toggle")).click();

    // 6. Verify invalid credentials show accessible error alert
    final WebElement userInput = driver.findElement(By.id("login-username"));
    final WebElement passInput = driver.findElement(By.id("login-password"));
    userInput.clear();
    userInput.sendKeys(username);
    passInput.clear();
    passInput.sendKeys("definitely-wrong-password");
    driver.findElement(By.id("login-submit")).click();

    wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-error")));
    assertEquals("true", driver.findElement(By.id("login-username")).getAttribute("aria-invalid"));
    assertTrue(driver.findElement(By.id("login-error-text")).getText().contains("Invalid username or password"));

    // Drain expected 401 browser console entry from deliberate invalid-login test
    driver.manage().logs().get(LogType.BROWSER);

    // 7. Sign in with valid credentials -> lands on /ui/index.html with official sidebar logo
    userInput.clear();
    userInput.sendKeys(username);
    passInput.clear();
    passInput.sendKeys(password);
    driver.findElement(By.id("login-submit")).click();

    wait.until(ExpectedConditions.urlContains("/ui/index.html"));
    wait.until(d -> d.findElement(By.id("auth-user")).getText().contains(username));

    final WebElement sidebarLogo = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("img.brand-mark-img")));
    assertTrue(Boolean.TRUE.equals(js.executeScript(
        "return arguments[0].complete && arguments[0].naturalWidth > 0;", sidebarLogo)),
        "Sidebar must display /ui/brand-mark.svg");

    // Verify metric cards & JVM Heap meter populate
    wait.until(d -> !d.findElements(By.cssSelector("#metric-cards .metric-card")).isEmpty());
    assertTrue(driver.findElement(By.id("heap-meter-wrap")).isDisplayed(), "JVM Heap meter should be visible on dashboard");
  }

  @Test
  @Order(2)
  void createAllSevenConnectorAndResourceTypesViaUiModalsAndTestAllStatus() {
    // 1. Authority Group
    navigateTo("authority-groups");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(authGroupName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Authority Group");
    saveEditorAndWaitForRow(authGroupName);

    // 2. User Mapping Connection (RegexpMapper)
    navigateTo("mapping-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(mappingName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Regexp Mapping");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.authorities.mappers.regexp.RegexpMapper");
    waitForConnectorTabLoaded();
    saveEditorAndWaitForRow(mappingName);
    runTestAllAndVerifyStatusBadge(mappingName);

    // 3. Authority Connection (NullAuthority) linked to Authority Group + Prerequisite Mapping
    navigateTo("authority-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(authorityName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Authority");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.authorities.authorities.nullauthority.NullAuthority");
    selectByValue(By.id("conn-authgroup"), authGroupName);
    selectByValue(By.id("conn-prereq"), mappingName);
    waitForConnectorTabLoaded();
    saveEditorAndWaitForRow(authorityName);
    runTestAllAndVerifyStatusBadge(authorityName);

    // 4. Transformation Connection (NullConnector)
    navigateTo("transformation-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(transformName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Transform");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.agents.transformation.nullconnector.NullConnector");
    waitForConnectorTabLoaded();
    saveEditorAndWaitForRow(transformName);
    runTestAllAndVerifyStatusBadge(transformName);

    // 5. Output Connection (NullConnector) + View Modal
    navigateTo("output-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(outputName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Output");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.agents.output.nullconnector.NullConnector");
    waitForConnectorTabLoaded();
    saveEditorAndWaitForRow(outputName);

    // Verify View modal displays live Connection working status
    clickRowButton(outputName, "View");
    waitForDialogOpen("view-dialog");
    wait.until(d -> d.findElement(By.id("view-summary")).getText().contains("Connection working"));
    driver.findElement(By.id("view-close")).click();
    waitForDialogClosed("view-dialog");

    // 6. Notification Connection (EmailConnector) — configure native "Server" tab required by EmailConnector JS validation
    navigateTo("notification-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(notificationName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E Notification");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.crawler.notifications.email.EmailConnector");
    waitForConnectorTabLoaded();
    final WebElement serverTab = wait.until(d -> d.findElements(By.cssSelector("#editor-tabs .tab-btn"))
        .stream().filter(b -> b.getText().contains("Server")).findFirst().orElse(null));
    serverTab.click();
    final WebElement mailHost = wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector("#connector-ui-host input[name='server']")));
    mailHost.sendKeys("smtp.example.local");
    driver.findElement(By.cssSelector("#connector-ui-host input[name='port']")).sendKeys("25");
    saveEditorAndWaitForRow(notificationName);

    // 7. Repository Connection (FileConnector, name includes space + dot) + Test All + Table Search
    navigateTo("repository-connections");
    openCreateDialog();
    driver.findElement(By.id("conn-name")).sendKeys(repoName);
    driver.findElement(By.id("conn-desc")).sendKeys("Selenium E2E File System Repo");
    selectByValue(By.id("conn-class"), "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector");
    selectByValue(By.id("conn-authgroup"), authGroupName);
    waitForConnectorTabLoaded();
    saveEditorAndWaitForRow(repoName);
    runTestAllAndVerifyStatusBadge(repoName);

    // Verify instant client-side table search filter
    final WebElement searchBox = driver.findElement(By.id("table-search"));
    searchBox.sendKeys(suffix);
    wait.until(d -> d.findElement(By.id("table-count-pill")).getText().contains("1 of"));
    assertTrue(findRowContaining(repoName).isDisplayed());
    searchBox.clear();
    js.executeScript("arguments[0].dispatchEvent(new Event('input', {bubbles:true}));", searchBox);
  }

  @Test
  @Order(3)
  void createMultiStageJobVerifyPipelineOrderingConfigureNativePathsAndRunCrawl() throws Exception {
    navigateTo("jobs");
    openCreateDialog();

    driver.findElement(By.id("job-description")).sendKeys(jobDescription);
    selectByValue(By.id("job-repo"), repoName);

    // Select our Output in the default Output row
    final WebElement defaultOutSelect = wait.until(ExpectedConditions.presenceOfElementLocated(
        By.cssSelector("#job-pipeline-list .dynamic-row[data-is-output='true'] select")));
    new Select(defaultOutSelect).selectByValue(outputName);

    // Click "+ Transformation" -> must insert Transformation BEFORE the Output stage!
    driver.findElement(By.id("btn-add-transform-stage")).click();
    wait.until(d -> d.findElements(By.cssSelector("#job-pipeline-list .dynamic-row")).size() >= 2);
    final List<WebElement> pipelineRows = driver.findElements(By.cssSelector("#job-pipeline-list .dynamic-row"));
    assertEquals("false", pipelineRows.get(0).getAttribute("data-is-output"),
        "Transformation stage must be inserted BEFORE Output stage");
    assertEquals("true", pipelineRows.get(1).getAttribute("data-is-output"),
        "Output stage must remain AFTER Transformation stage");
    new Select(pipelineRows.get(0).findElement(By.tagName("select"))).selectByValue(transformName);

    // Assert visual Pipeline Flow Diagram renders: 1 · Repository -> 2 · Transform -> 3 · Output
    wait.until(d -> List.of("1 · Repository", "2 · Transform", "3 · Output")
        .equals(readBadgeTexts("#job-pipeline-diagram .pipe-badge")));

    // Verify Scheduling tab human-friendly duration controls & preset chips
    driver.findElement(By.cssSelector("#editor-tabs .tab-btn[data-tab='job-schedule']")).click();
    driver.findElement(By.cssSelector("[data-sched-preset='nightly']")).click();
    assertEquals(7, driver.findElements(By.cssSelector("#job-schedules-list .dow-chip")).size(),
        "Nightly schedule window should render 7 Day-of-Week toggle chips");

    // Click FileConnector's native "Paths" tab and add our temp crawl directory via native UI!
    final WebElement pathsTab = wait.until(d -> d.findElements(By.cssSelector("#editor-tabs .tab-btn"))
        .stream().filter(b -> b.getText().contains("Paths")).findFirst().orElse(null));
    pathsTab.click();

    final WebElement pathInput = wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector("#connector-ui-host input[name='s0_specpath']")));
    pathInput.sendKeys(crawlDir.toAbsolutePath().toString());
    final List<WebElement> addButtons = driver.findElements(By.cssSelector("#connector-ui-host input[type='button'][value='Add']"));
    addButtons.get(addButtons.size() - 1).click();

    // Wait until native process round-trip renders the added crawl path in the panel
    final String crawlPathStr = crawlDir.toAbsolutePath().toString();
    wait.until(d -> d.findElement(By.id("connector-ui-host")).getText().contains(crawlPathStr));

    // Save job
    driver.findElement(By.cssSelector("#editor-form button[type='submit']")).click();
    waitForDialogClosed("editor-dialog");
    wait.until(d -> findRowContaining(jobDescription) != null);

    // Verify Job View modal displays Pipeline Flow Diagram + native specification view
    clickRowButton(jobDescription, "View");
    waitForDialogOpen("view-dialog");
    wait.until(d -> List.of("1 · Repository", "2 · Transform", "3 · Output")
        .equals(readBadgeTexts("#view-pipeline-diagram .pipe-badge")));
    wait.until(d -> d.findElement(By.id("view-connector-html")).getText().contains(crawlPathStr));
    driver.findElement(By.id("view-close")).click();
    waitForDialogClosed("view-dialog");

    // Navigate to Status & Job Management, click Start, and wait until status reaches "done"
    navigateTo("job-statuses");
    wait.until(d -> findRowContaining(jobDescription) != null);
    clickRowButton(jobDescription, "Start");

    final long deadline = System.currentTimeMillis() + 50_000L;
    boolean done = false;
    while (System.currentTimeMillis() < deadline) {
      driver.findElement(By.id("btn-refresh")).click();
      Thread.sleep(1200L);
      final WebElement row = findRowContaining(jobDescription);
      if (row != null) {
        final List<WebElement> pills = row.findElements(By.cssSelector("td[data-label='Status'] .pill"));
        if (!pills.isEmpty() && "done".equalsIgnoreCase(pills.get(0).getText().trim())) {
          final String processed = row.findElement(By.cssSelector("td[data-label='Processed']"))
              .getText().replace(">", "").trim();
          assertTrue(Integer.parseInt(processed) >= 2, "Expected >= 2 processed docs in UI table, got: " + processed);
          assertEquals("100%", row.findElement(By.cssSelector("td[data-label='Progress']")).getText().trim());
          done = true;
          break;
        }
      }
    }
    assertTrue(done, "Crawl job did not reach 'done' state in Status & Job Management UI");
  }

  @Test
  @Order(4)
  void runAllSixReportsInBrowserVerifyChartsMultiSelectFiltersAndExports() {
    // 1. Document Status Report
    navigateTo("report-document");
    selectReportConnection(repoName);
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElement(By.id("report-tbody")).getText().contains("alpha.txt"));
    assertTrue(driver.findElement(By.id("report-tbody")).getText().contains("beta.md"));
    assertTrue(driver.findElement(By.cssSelector("#report-chart-host .chart-card")).isDisplayed());
    assertTrue(driver.findElement(By.id("report-export-csv")).isEnabled(), "Export CSV should be enabled");
    assertTrue(driver.findElement(By.id("report-export-json")).isEnabled(), "Export JSON should be enabled");

    // Multi-select state picker + case-insensitive regex + Active Time Offset
    driver.findElement(By.id("report-state-summary")).click();
    driver.findElement(By.cssSelector("#report-state-list input[value='previouslyprocessed']")).click();
    assertEquals("1 selected", driver.findElement(By.id("report-state-summary")).getText().trim());
    driver.findElement(By.id("report-filter")).sendKeys(".*ALPHA\\.TXT");
    driver.findElement(By.id("report-insensitive")).click();
    driver.findElement(By.id("report-offset")).sendKeys("1");
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElements(By.cssSelector("#report-tbody tr")).size() == 1
        && d.findElement(By.id("report-tbody")).getText().contains("alpha.txt"));

    // 2. Queue Status Report + SVG stacked bar chart
    navigateTo("report-queue");
    selectReportConnection(repoName);
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElement(By.id("report-chart-host")).getText().contains("Queue Distribution")
        && !d.findElements(By.cssSelector("#report-chart-host svg.chart-svg")).isEmpty());
    assertFalse(driver.findElements(By.cssSelector("#report-tbody tr")).isEmpty());

    // 3. Simple History Report + Quick Time Preset + Multi-select Activity Picker
    navigateTo("report-simple");
    selectReportConnection(repoName);
    assertTrue(driver.findElement(By.cssSelector("#report-range-presets .chip-btn[data-range='1h']"))
        .getAttribute("class").contains("active"));
    wait.until(d -> !d.findElements(By.cssSelector("#report-activity-list input[type='checkbox']")).isEmpty());
    driver.findElement(By.id("report-activity-summary")).click();
    driver.findElement(By.cssSelector("#report-activity-list input[value='read document']")).click();
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#report-chart-host .chart-kpi-strip")));
    wait.until(d -> d.findElements(By.cssSelector("#report-tbody tr")).size() >= 2);

    // 4. Maximum Activity Report + SVG bar chart
    navigateTo("report-maxactivity");
    selectReportConnection(repoName);
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElement(By.id("report-chart-host")).getText().contains("Peak Activity Rate")
        && !d.findElements(By.cssSelector("#report-chart-host svg.chart-svg")).isEmpty());
    assertFalse(driver.findElements(By.cssSelector("#report-tbody tr")).isEmpty());

    // 5. Maximum Bandwidth Report + SVG bar chart
    navigateTo("report-maxbandwidth");
    selectReportConnection(repoName);
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElement(By.id("report-chart-host")).getText().contains("Peak Bandwidth")
        && !d.findElements(By.cssSelector("#report-chart-host svg.chart-svg")).isEmpty());
    assertFalse(driver.findElements(By.cssSelector("#report-tbody tr")).isEmpty());

    // 6. Result Histogram Report + SVG bar chart
    navigateTo("report-result");
    selectReportConnection(repoName);
    driver.findElement(By.cssSelector("#report-form button[type='submit']")).click();
    wait.until(d -> d.findElement(By.id("report-chart-host")).getText().contains("Result Code Distribution")
        && !d.findElements(By.cssSelector("#report-chart-host svg.chart-svg")).isEmpty());
    assertFalse(driver.findElements(By.cssSelector("#report-tbody tr")).isEmpty());
  }

  @Test
  @Order(5)
  void gitOpsDiffCardsDashboardCmdKActivityTailI18nSidebarRailAndCleanupWork() throws Exception {
    // 1. GitOps Export & Visual Dry-Run Diff Cards
    navigateTo("config");
    wait.until(ExpectedConditions.elementToBeClickable(By.id("btn-export-load"))).click();
    wait.until(d -> {
      final String val = d.findElement(By.id("config-editor")).getAttribute("value");
      return val != null && val.contains(repoName);
    });
    final String yaml = driver.findElement(By.id("config-editor")).getAttribute("value");
    assertTrue(yaml.contains(outputName) && yaml.contains(mappingName) && yaml.contains(notificationName));

    driver.findElement(By.id("btn-import-dryrun")).click();
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#config-diff-cards .diff-item")));
    final String diffText = driver.findElement(By.id("config-diff-cards")).getText();
    assertTrue(diffText.contains("Dry-Run Plan") && diffText.contains("Valid"));

    // 2. Dashboard reflects completed setup (onboarding hidden, Recent Jobs shows done)
    navigateTo("dashboard");
    wait.until(d -> d.findElement(By.id("dashboard-jobs-list")).getText().contains(jobDescription));
    assertFalse(driver.findElement(By.id("dashboard-onboarding")).isDisplayed(),
        "Onboarding checklist should hide once crawl setup exists");

    // 3. Global Cmd+K Entity Search finds and opens our repository connection directly
    driver.findElement(By.id("btn-command-palette")).click();
    waitForDialogOpen("command-dialog");
    driver.findElement(By.id("command-input")).sendKeys(repoName);
    final WebElement entityCmd = wait.until(d -> d.findElements(By.cssSelector("#command-results .cmd-item"))
        .stream().filter(b -> b.getText().contains("View " + repoName)).findFirst().orElse(null));
    entityCmd.click();
    waitForDialogOpen("view-dialog");
    wait.until(d -> d.findElement(By.id("view-summary")).getText().contains(repoName));
    driver.findElement(By.id("view-close")).click();
    waitForDialogClosed("view-dialog");

    // 4. Live Activity Tail Drawer streams real history rows
    driver.findElement(By.id("btn-activity-tail")).click();
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("activity-drawer")));
    selectByValue(By.id("tail-conn"), repoName);
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#tail-list .tail-row")));
    driver.findElement(By.id("tail-close")).click();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("activity-drawer")));

    // 5. Collapsible Sidebar Rail, Keyboard Shortcuts Dialog & 4-Locale i18n
    driver.findElement(By.id("btn-sidebar-collapse")).click();
    assertTrue(Boolean.TRUE.equals(js.executeScript("return document.documentElement.classList.contains('sidebar-collapsed');")));
    driver.findElement(By.id("btn-sidebar-collapse")).click();
    assertFalse(Boolean.TRUE.equals(js.executeScript("return document.documentElement.classList.contains('sidebar-collapsed');")));

    driver.findElement(By.id("btn-shortcuts")).click();
    waitForDialogOpen("shortcuts-dialog");
    driver.findElement(By.id("shortcuts-close")).click();
    waitForDialogClosed("shortcuts-dialog");

    selectByValue(By.id("locale-select"), "es");
    assertEquals("Resumen", driver.findElement(By.cssSelector(".nav-btn[data-view='dashboard'] .nav-label")).getText().trim());
    selectByValue(By.id("locale-select"), "en");
    assertEquals("Overview", driver.findElement(By.cssSelector(".nav-btn[data-view='dashboard'] .nav-label")).getText().trim());

    // 6. Clean up all created resources via the UI in dependency order
    navigateTo("jobs");
    waitForTableLoaded();
    final WebElement jobRow = wait.until(d -> findRowContaining(jobDescription));
    final String jobId = jobRow.findElement(By.tagName("th")).getText().trim();
    deleteRowInView("jobs", jobDescription, false);
    // Wait until AgentsDaemon finishes async job deletion (job-statuses shows jobId while deleting)
    waitUntilRowGoneAfterRefresh(jobDescription, 45_000L);
    navigateTo("job-statuses");
    waitUntilRowGoneAfterRefresh(jobId, 45_000L);
    deleteRowInView("repository-connections", repoName, true);
    deleteRowInView("output-connections", outputName, true);
    deleteRowInView("transformation-connections", transformName, true);
    deleteRowInView("notification-connections", notificationName, true);
    deleteRowInView("authority-connections", authorityName, true);
    deleteRowInView("mapping-connections", mappingName, true);
    deleteRowInView("authority-groups", authGroupName, true);

    // 7. Sign Out redirects cleanly to /ui/login.html?signedOut=1
    driver.findElement(By.id("btn-signout")).click();
    wait.until(d -> d.getCurrentUrl().contains("/ui/login.html") && d.getCurrentUrl().contains("signedOut=1"));
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-notice")));
    assertTrue(driver.findElement(By.id("login-notice-text")).getText().contains("signed out"));

    // 8. Assert ZERO SEVERE browser console/JS errors across entire E2E session
    final List<String> severeLogs = new ArrayList<>();
    for (final LogEntry entry : driver.manage().logs().get(LogType.BROWSER)) {
      if (entry.getLevel().intValue() >= Level.SEVERE.intValue()) {
        severeLogs.add(entry.getMessage());
      }
    }
    assertTrue(severeLogs.isEmpty(), "Browser console SEVERE errors detected: " + severeLogs);
  }

  private static void navigateTo(final String viewKey) {
    final WebElement btn = wait.until(ExpectedConditions.elementToBeClickable(
        By.cssSelector(".nav-btn[data-view='" + viewKey + "']")));
    btn.click();
    wait.until(d -> ("#" + viewKey).equals(js.executeScript("return window.location.hash;")));
  }

  private static void openCreateDialog() {
    wait.until(ExpectedConditions.elementToBeClickable(By.id("btn-create"))).click();
    waitForDialogOpen("editor-dialog");
  }

  private static void waitForDialogOpen(final String dialogId) {
    wait.until(d -> Boolean.TRUE.equals(js.executeScript(
        "const dlg = document.getElementById(arguments[0]); return Boolean(dlg && dlg.open);", dialogId)));
  }

  private static void waitForDialogClosed(final String dialogId) {
    wait.until(d -> Boolean.TRUE.equals(js.executeScript(
        "const dlg = document.getElementById(arguments[0]); return !dlg || !dlg.open;", dialogId)));
  }

  private static void waitForConnectorTabLoaded() {
    wait.until(d -> Boolean.TRUE.equals(js.executeScript(
        "const el = document.getElementById('connector-ui-status'); return !el || el.hidden === true;")));
  }

  private static void selectByValue(final By locator, final String value) {
    wait.until(d -> {
      try {
        final List<WebElement> elems = d.findElements(locator);
        if (elems.isEmpty()) return false;
        return Boolean.TRUE.equals(js.executeScript(
            "return Array.from(arguments[0].options || []).some(o => o.value === arguments[1]);",
            elems.get(0), value));
      } catch (Exception ignored) {
        return false;
      }
    });
    wait.until(d -> {
      try {
        new Select(d.findElement(locator)).selectByValue(value);
        return true;
      } catch (Exception ignored) {
        return false;
      }
    });
  }

  private static WebElement findRowContaining(final String text) {
    for (final WebElement tr : driver.findElements(By.cssSelector("#resource-tbody tr"))) {
      try {
        if (tr.getText().contains(text)) {
          return tr;
        }
      } catch (Exception ignored) {
        // Row re-rendered mid-check
      }
    }
    return null;
  }

  private static void clickRowButton(final String rowText, final String exactButtonLabel) {
    wait.until(d -> {
      final WebElement row = findRowContaining(rowText);
      if (row == null) return false;
      for (final WebElement btn : row.findElements(By.tagName("button"))) {
        if (exactButtonLabel.equals(btn.getText().trim())) {
          js.executeScript("arguments[0].scrollIntoView({block: 'center', inline: 'nearest'});", btn);
          btn.click();
          return true;
        }
      }
      return false;
    });
  }

  private static void saveEditorAndWaitForRow(final String expectedRowText) {
    driver.findElement(By.cssSelector("#editor-form button[type='submit']")).click();
    waitForDialogClosed("editor-dialog");
    wait.until(d -> findRowContaining(expectedRowText) != null);
  }

  private static void runTestAllAndVerifyStatusBadge(final String rowText) {
    driver.findElement(By.id("btn-test-all")).click();
    wait.until(d -> {
      final WebElement row = findRowContaining(rowText);
      return row != null && !row.findElements(By.cssSelector(".conn-status-cell .pill")).isEmpty();
    });
  }

  private static void selectReportConnection(final String connName) {
    selectByValue(By.id("report-conn"), connName);
  }

  private static void waitForTableLoaded() {
    wait.until(d -> Boolean.TRUE.equals(js.executeScript(
        "const tb = document.getElementById('resource-tbody');"
            + "if (!tb) return false;"
            + "if (tb.querySelector('.skeleton-row')) return false;"
            + "const rows = tb.querySelectorAll('tr');"
            + "return rows.length > 0 && tb.textContent.trim().length > 0;")));
  }

  private static void waitUntilRowGoneAfterRefresh(final String rowText, final long timeoutMs) throws InterruptedException {
    final long deadline = System.currentTimeMillis() + timeoutMs;
    boolean gone = false;
    while (System.currentTimeMillis() < deadline) {
      waitForTableLoaded();
      if (!driver.findElement(By.id("resource-tbody")).getText().contains(rowText)) {
        gone = true;
        break;
      }
      Thread.sleep(1000L);
      driver.findElement(By.id("btn-refresh")).click();
      Thread.sleep(300L);
    }
    assertTrue(gone, "Row '" + rowText + "' did not disappear from table within " + timeoutMs + "ms");
  }

  private static void deleteRowInView(final String viewKey, final String rowText, final boolean waitUntilRemoved) {
    navigateTo(viewKey);
    waitForTableLoaded();
    wait.until(d -> findRowContaining(rowText) != null);
    clickRowButton(rowText, "Delete");
    waitForDialogOpen("confirm-dialog");
    driver.findElement(By.id("confirm-ok-btn")).click();
    waitForDialogClosed("confirm-dialog");
    if (waitUntilRemoved) {
      wait.until(d -> {
        final Boolean loaded = (Boolean) js.executeScript(
            "const tb = document.getElementById('resource-tbody');"
                + "return Boolean(tb && !tb.querySelector('.skeleton-row') && tb.querySelectorAll('tr').length > 0 && tb.textContent.trim().length > 0);");
        return Boolean.TRUE.equals(loaded) && !d.findElement(By.id("resource-tbody")).getText().contains(rowText);
      });
    }
  }

  @SuppressWarnings("unchecked")
  private static List<String> readBadgeTexts(final String cssSelector) {
    final Object result = js.executeScript(
        "return Array.from(document.querySelectorAll(arguments[0])).map(e => e.textContent.trim());",
        cssSelector);
    if (result instanceof List<?> list) {
      return list.stream().map(String::valueOf).toList();
    }
    return List.of();
  }
}
