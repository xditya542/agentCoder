package com.agentcoder.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Step 3: verifies generated code by compiling/running it in a sandbox.
 * Generated programs never run on this host.
 *
 * Sandbox chain (first reachable one wins):
 *   1. Judge0 CE  - self-hosted (default http://localhost:2358) or RapidAPI.
 *   2. Piston     - free fallback, only if Judge0 is unreachable.
 *                   NOTE: the public Piston API (emkc.org) became
 *                   whitelist-only in Feb 2026, so this step works with a
 *                   self-hosted/whitelisted Piston (PISTON_URL) and is
 *                   skipped gracefully otherwise.
 *   3. Wandbox    - free public fallback, no API key needed. This is what
 *                   gives real output when neither Judge0 nor Piston is
 *                   reachable.
 *
 * A real code error (compile error, crash, wrong exit code) from ANY
 * sandbox is returned as a normal failure so the Reviewer/Coder fix loop
 * can repair it. Only "sandbox itself unreachable" counts as an
 * infrastructure error, which never wastes fix iterations.
 */
@Service
public class SandboxService {

    private static final Logger log = LoggerFactory.getLogger(SandboxService.class);

    /**
     * Responses are read as raw String and parsed with this mapper instead
     * of RestClient's .body(Class): Wandbox returns its JSON with
     * content-type application/octet-stream, which Spring's default
     * converters reject ("no suitable HttpMessageConverter found").
     * Reading String works for any content type.
     */
    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** Judge0 CE language ids (https://ce.judge0.com/languages). */
    private static final Map<String, Integer> LANGUAGE_IDS = Map.ofEntries(
            Map.entry("c", 50),
            Map.entry("cpp", 54),
            Map.entry("c++", 54),
            Map.entry("csharp", 51),
            Map.entry("c#", 51),
            Map.entry("go", 60),
            Map.entry("java", 62),
            Map.entry("javascript", 63),
            Map.entry("js", 63),
            Map.entry("kotlin", 78),
            Map.entry("php", 68),
            Map.entry("python", 71),
            Map.entry("python3", 71),
            Map.entry("ruby", 72),
            Map.entry("rust", 73),
            Map.entry("swift", 83),
            Map.entry("typescript", 74),
            Map.entry("ts", 74));

    /** Piston language name + file name per normalized language. */
    private static final Map<String, String[]> PISTON_LANGUAGES = Map.ofEntries(
            Map.entry("c", new String[]{"c", "main.c"}),
            Map.entry("cpp", new String[]{"c++", "main.cpp"}),
            Map.entry("c++", new String[]{"c++", "main.cpp"}),
            Map.entry("csharp", new String[]{"csharp", "Program.cs"}),
            Map.entry("c#", new String[]{"csharp", "Program.cs"}),
            Map.entry("go", new String[]{"go", "main.go"}),
            Map.entry("java", new String[]{"java", "Main.java"}),
            Map.entry("javascript", new String[]{"javascript", "main.js"}),
            Map.entry("js", new String[]{"javascript", "main.js"}),
            Map.entry("kotlin", new String[]{"kotlin", "Main.kt"}),
            Map.entry("php", new String[]{"php", "main.php"}),
            Map.entry("python", new String[]{"python", "main.py"}),
            Map.entry("python3", new String[]{"python", "main.py"}),
            Map.entry("ruby", new String[]{"ruby", "main.rb"}),
            Map.entry("rust", new String[]{"rust", "main.rs"}),
            Map.entry("swift", new String[]{"swift", "main.swift"}),
            Map.entry("typescript", new String[]{"typescript", "main.ts"}),
            Map.entry("ts", new String[]{"typescript", "main.ts"}));

    /** Wandbox compiler names (https://wandbox.org/api/list.json). */
    private static final Map<String, String> WANDBOX_COMPILERS = Map.ofEntries(
            Map.entry("c", "gcc-13.2.0-c"),
            Map.entry("cpp", "gcc-13.2.0"),
            Map.entry("c++", "gcc-13.2.0"),
            Map.entry("csharp", "dotnetcore-8.0.402"),
            Map.entry("c#", "dotnetcore-8.0.402"),
            Map.entry("go", "go-1.23.12"),
            Map.entry("java", "openjdk-jdk-21+35"),
            Map.entry("javascript", "nodejs-20.17.0"),
            Map.entry("js", "nodejs-20.17.0"),
            Map.entry("php", "php-8.3.12"),
            Map.entry("python", "cpython-3.13.18"),
            Map.entry("python3", "cpython-3.13.18"),
            Map.entry("ruby", "ruby-3.3.11"),
            Map.entry("rust", "rust-1.82.0"),
            Map.entry("swift", "swift-6.0.1"),
            Map.entry("typescript", "typescript-5.6.2"),
            Map.entry("ts", "typescript-5.6.2"));

    /** Paiza.IO language names (guest API, no key needed). */
    private static final Map<String, String> PAIZA_LANGUAGES = Map.ofEntries(
            Map.entry("c", "c"),
            Map.entry("cpp", "cpp"),
            Map.entry("c++", "cpp"),
            Map.entry("csharp", "csharp"),
            Map.entry("c#", "csharp"),
            Map.entry("go", "go"),
            Map.entry("java", "java"),
            Map.entry("javascript", "javascript"),
            Map.entry("js", "javascript"),
            Map.entry("kotlin", "kotlin"),
            Map.entry("php", "php"),
            Map.entry("python", "python3"),
            Map.entry("python3", "python3"),
            Map.entry("ruby", "ruby"),
            Map.entry("rust", "rust"),
            Map.entry("swift", "swift"),
            Map.entry("typescript", "typescript"),
            Map.entry("ts", "typescript"));

    private final RestClient judge0Client;
    private final RestClient pistonClient;
    private final RestClient wandboxClient;
    private final RestClient paizaClient;
    private final String apiKey;
    private final String apiHost;
    private final boolean pistonFallbackEnabled;
    private final boolean wandboxFallbackEnabled;

    public SandboxService(@Value("${app.judge0.base-url}") String judge0BaseUrl,
                          @Value("${app.judge0.api-key:}") String apiKey,
                          @Value("${app.judge0.api-host:}") String apiHost,
                          @Value("${app.judge0.timeout-seconds}") long timeoutSeconds,
                          @Value("${app.sandbox.piston-url:https://emkc.org/api/v2/piston}") String pistonUrl,
                          @Value("${app.sandbox.piston-fallback:true}") boolean pistonFallbackEnabled,
                          @Value("${app.sandbox.wandbox-url:https://wandbox.org/api}") String wandboxUrl,
                          @Value("${app.sandbox.wandbox-fallback:true}") boolean wandboxFallbackEnabled) {
        this.judge0Client = client(judge0BaseUrl, timeoutSeconds);
        this.pistonClient = client(pistonUrl, timeoutSeconds);
        this.wandboxClient = client(wandboxUrl, timeoutSeconds);
        this.paizaClient = client("https://paiza.io", timeoutSeconds);
        this.apiKey = apiKey;
        this.apiHost = apiHost;
        this.pistonFallbackEnabled = pistonFallbackEnabled;
        this.wandboxFallbackEnabled = wandboxFallbackEnabled;
    }

    private static RestClient client(String baseUrl, long timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    public boolean supports(String language) {
        return language != null && LANGUAGE_IDS.containsKey(language.trim().toLowerCase());
    }

    /**
     * Compiles and runs {@code code} with {@code stdin} as standard input.
     * Never throws. Judge0 first; if Judge0 itself is unreachable, the free
     * Piston/Wandbox fallbacks run the code so the user still sees real
     * output. Infrastructure errors are only returned when every sandbox
     * is unreachable, so the orchestrator falls back to static review
     * instead of looping the CoderAgent on errors that are not code faults.
     */
    public ExecutionResult execute(String code, String language, String stdin) {
        String normalized = language == null ? "" : language.trim().toLowerCase();
        if (!LANGUAGE_IDS.containsKey(normalized)) {
            return ExecutionResult.failure("Sandbox", "Unsupported language: " + language, false);
        }
        String input = stdin == null ? "" : stdin;

        ExecutionResult judge0 = executeOnJudge0(code, normalized, input);
        if (!judge0.infrastructureError()) {
            return judge0;
        }
        log.info("Judge0 unreachable ({}), trying free sandbox fallbacks", judge0.stderr());

        StringBuilder infraErrors = new StringBuilder(judge0.stderr());
        if (pistonFallbackEnabled) {
            ExecutionResult piston = executeOnPiston(code, normalized, input);
            if (!piston.infrastructureError()) {
                return piston;
            }
            infraErrors.append("\nPiston fallback also failed: ").append(piston.stderr());
        }
        ExecutionResult paiza = executeOnPaiza(code, normalized, input);
        if (!paiza.infrastructureError()) {
            return paiza;
        }
        infraErrors.append("\nPaiza fallback also failed: ").append(paiza.stderr());
        if (wandboxFallbackEnabled) {
            ExecutionResult wandbox = executeOnWandbox(code, normalized, input);
            if (!wandbox.infrastructureError()) {
                return wandbox;
            }
            infraErrors.append("\nWandbox fallback also failed: ").append(wandbox.stderr());
        }
        return ExecutionResult.failure("Sandbox", infraErrors.toString(), true);
    }

    // ------------------------------------------------------------- Judge0

    private ExecutionResult executeOnJudge0(String code, String language, String stdin) {
        try {
            RestClient.RequestBodySpec request = judge0Client.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/submissions")
                            .queryParam("base64_encoded", false)
                            .queryParam("wait", true)
                            .build())
                    .contentType(MediaType.APPLICATION_JSON);
            if (apiKey != null && !apiKey.isBlank()) {
                request = request.header("X-RapidAPI-Key", apiKey);
            }
            if (apiHost != null && !apiHost.isBlank()) {
                request = request.header("X-RapidAPI-Host", apiHost);
            }

            Judge0Response response = parse(request
                    .body(new Judge0Request(code, LANGUAGE_IDS.get(language), stdin))
                    .retrieve()
                    .body(String.class), Judge0Response.class);

            if (response == null || response.status() == null) {
                return ExecutionResult.failure("Judge0", "Judge0 returned an empty response", true);
            }
            boolean accepted = response.status().id() != null && response.status().id() == 3;
            return new ExecutionResult(
                    accepted,
                    nullToEmpty(response.stdout()),
                    nullToEmpty(response.stderr()),
                    nullToEmpty(response.compileOutput()),
                    response.status().description() == null ? "Unknown" : response.status().description(),
                    false,
                    "Judge0");
        } catch (RuntimeException ex) {
            log.warn("Judge0 execution failed: {}", ex.getMessage());
            return ExecutionResult.failure("Judge0", "Judge0 unreachable: " + cleanError(ex), true);
        }
    }

    // ------------------------------------------------------------- Piston

    private ExecutionResult executeOnPiston(String code, String language, String stdin) {
        String[] piston = PISTON_LANGUAGES.get(language);
        if (piston == null) {
            return ExecutionResult.failure("Piston", "Piston does not support: " + language, true);
        }
        try {
            PistonResponse response = parse(pistonClient.post()
                    .uri("/execute")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new PistonRequest(piston[0], "*",
                            List.of(new PistonFile(piston[1], code)), stdin, 10_000))
                    .retrieve()
                    .body(String.class), PistonResponse.class);

            if (response == null || response.run() == null) {
                String message = response == null ? "empty response"
                        : nullToEmpty(response.message());
                return ExecutionResult.failure("Piston", "Piston unavailable: " + message, true);
            }
            String compileOutput = response.compile() == null ? ""
                    : nullToEmpty(response.compile().stderr());
            boolean compileOk = response.compile() == null
                    || (response.compile().code() != null && response.compile().code() == 0);
            boolean runOk = response.run().code() != null && response.run().code() == 0
                    && (response.run().signal() == null || response.run().signal().isBlank());
            boolean accepted = compileOk && runOk;
            return new ExecutionResult(
                    accepted,
                    nullToEmpty(response.run().stdout()),
                    nullToEmpty(response.run().stderr()),
                    compileOutput,
                    accepted ? "Accepted" : "Error",
                    false,
                    "Piston (Judge0 unreachable, free fallback)");
        } catch (RuntimeException ex) {
            // Includes HTTP 401/403 when the public Piston API rejects
            // non-whitelisted callers - that is an infrastructure issue,
            // not a code error, so the next fallback gets its chance.
            log.warn("Piston execution failed: {}", ex.getMessage());
            return ExecutionResult.failure("Piston", "Piston unreachable: " + cleanError(ex), true);
        }
    }

    // -------------------------------------------------------------- Paiza

    /**
     * Paiza.IO guest runner - free, no API key, and not behind a
     * Cloudflare block for datacenter IPs (unlike Wandbox on Render).
     * Create a runner, then poll get_details until it completes.
     */
    private ExecutionResult executeOnPaiza(String code, String language, String stdin) {
        String paizaLanguage = PAIZA_LANGUAGES.get(language);
        if (paizaLanguage == null) {
            return ExecutionResult.failure("Paiza", "Paiza does not support: " + language, true);
        }
        try {
            PaizaCreateResponse created = parse(paizaClient.post()
                    .uri("/runners/create")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new PaizaCreateRequest(code, paizaLanguage, stdin, "guest"))
                    .retrieve()
                    .body(String.class), PaizaCreateResponse.class);
            if (created == null || created.id() == null) {
                return ExecutionResult.failure("Paiza", "Paiza returned an empty response", true);
            }
            PaizaDetailsResponse details = null;
            for (int attempt = 0; attempt < 20; attempt++) {
                Thread.sleep(1500);
                details = parse(paizaClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/runners/get_details")
                                .queryParam("id", created.id())
                                .queryParam("api_key", "guest")
                                .build())
                        .retrieve()
                        .body(String.class), PaizaDetailsResponse.class);
                if (details != null && "completed".equals(details.status())) {
                    break;
                }
            }
            if (details == null || !"completed".equals(details.status())) {
                return ExecutionResult.failure("Paiza", "Paiza run timed out", true);
            }
            boolean buildOk = details.buildResult() == null
                    || "success".equals(details.buildResult());
            boolean accepted = buildOk && "success".equals(details.result());
            String compileOutput = (nullToEmpty(details.buildStdout())
                    + nullToEmpty(details.buildStderr())).trim();
            return new ExecutionResult(
                    accepted,
                    nullToEmpty(details.stdout()),
                    nullToEmpty(details.stderr()),
                    compileOutput,
                    accepted ? "Accepted" : "Error",
                    false,
                    "Paiza (free sandbox fallback)");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ExecutionResult.failure("Paiza", "Paiza run interrupted", true);
        } catch (RuntimeException ex) {
            log.warn("Paiza execution failed: {}", ex.getMessage());
            return ExecutionResult.failure("Paiza", "Paiza unreachable: " + cleanError(ex), true);
        }
    }

    // ------------------------------------------------------------ Wandbox

    private ExecutionResult executeOnWandbox(String code, String language, String stdin) {
        String compiler = WANDBOX_COMPILERS.get(language);
        if (compiler == null) {
            return ExecutionResult.failure("Wandbox", "Wandbox does not support: " + language, true);
        }
        // Wandbox saves Java code as prog.java, where a public class Main
        // would not compile; dropping "public" keeps the same program valid.
        String wandboxCode = "java".equals(language)
                ? code.replaceFirst("public\\s+class\\s+Main", "class Main")
                : code;
        try {
            WandboxResponse response = null;
            // Wandbox occasionally reports container resource errors under
            // load; those are transient, so retry a couple of times.
            for (int attempt = 1; attempt <= 3; attempt++) {
                response = parse(wandboxClient.post()
                        .uri("/compile.json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                                + "AppleWebKit/537.36 (KHTML, like Gecko) "
                                + "Chrome/131.0.0.0 Safari/537.36")
                        .header("Accept", "application/json, text/plain, */*")
                        .header("Accept-Language", "en-US,en;q=0.9")
                        .header("Origin", "https://wandbox.org")
                        .header("Referer", "https://wandbox.org/")
                        .body(new WandboxRequest(wandboxCode, compiler, stdin))
                        .retrieve()
                        .body(String.class), WandboxResponse.class);
                if (response == null || !isWandboxInfrastructureError(response)) {
                    break;
                }
                log.warn("Wandbox runtime error on attempt {}, retrying", attempt);
                Thread.sleep(2000);
            }

            if (response == null || response.status() == null) {
                return ExecutionResult.failure("Wandbox", "Wandbox returned an empty response", true);
            }
            String compileOutput = nullToEmpty(response.compilerError());
            String programError = nullToEmpty(response.programError());
            // Wandbox infrastructure hiccups (container runtime errors) are
            // not code errors; let the orchestrator static-review. Wandbox
            // reports these in program_error as well as compiler_error, so
            // both fields must be checked.
            if (isWandboxInfrastructureError(response)) {
                String detail = (compileOutput + "\n" + programError).trim();
                return ExecutionResult.failure("Wandbox",
                        "Wandbox runtime error: " + detail, true);
            }
            boolean accepted = "0".equals(response.status().trim())
                    && (response.signal() == null || response.signal().isBlank());
            return new ExecutionResult(
                    accepted,
                    nullToEmpty(response.programOutput()),
                    programError,
                    compileOutput,
                    accepted ? "Accepted" : "Error",
                    false,
                    "Wandbox (Judge0 unreachable, free fallback)");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ExecutionResult.failure("Wandbox", "Wandbox run interrupted", true);
        } catch (RuntimeException ex) {
            log.warn("Wandbox execution failed: {}", ex.getMessage());
            return ExecutionResult.failure("Wandbox", "Wandbox unreachable: " + cleanError(ex), true);
        }
    }

    /** True when Wandbox's own container failed, in either error field. */
    private static boolean isWandboxInfrastructureError(WandboxResponse response) {
        String errors = nullToEmpty(response.compilerError())
                + "\n" + nullToEmpty(response.programError());
        return errors.contains("OCI runtime error")
                || errors.contains("Resource temporarily unavailable");
    }

    /** Parses a raw JSON body; null/blank stays null (empty response). */
    private static <T> T parse(String body, Class<T> type) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return JSON.readValue(body, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "could not parse sandbox response: " + ex.getOriginalMessage(), ex);
        }
    }

    /**
     * Turns a sandbox HTTP failure into one short, readable line. Some
     * sandboxes sit behind Cloudflare and answer a block with a full HTML
     * page; that page must never be shown to the user as "output".
     */
    private static String cleanError(RuntimeException ex) {
        String message = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        String lower = message.toLowerCase();
        if (lower.contains("cloudflare") || lower.contains("attention required")
                || lower.contains("you have been blocked")) {
            return "blocked by Cloudflare security (HTTP 403)";
        }
        if (lower.contains("<html") || lower.contains("<!doctype")) {
            String status = message.length() >= 3 ? message.substring(0, 3) : "";
            return "sandbox returned an HTML error page"
                    + (status.matches("\\d{3}") ? " (HTTP " + status + ")" : "");
        }
        String oneLine = message.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 200 ? oneLine.substring(0, 200) + "..." : oneLine;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Outcome of one sandbox run, whichever sandbox produced it. */
    public record ExecutionResult(boolean success, String stdout, String stderr,
                                  String compileOutput, String statusDescription,
                                  boolean infrastructureError, String source) {

        static ExecutionResult failure(String source, String message, boolean infrastructureError) {
            return new ExecutionResult(false, "", message, "", "Error", infrastructureError, source);
        }

        /** Everything the ReviewerAgent / CoderAgent need to see, in one block. */
        public String combinedOutput() {
            StringBuilder sb = new StringBuilder();
            sb.append("Sandbox: ").append(source).append('\n');
            sb.append("Status: ").append(statusDescription).append('\n');
            if (infrastructureError) {
                sb.append("Infrastructure error: the sandbox itself failed, this is not a code error.\n");
            }
            if (!compileOutput.isBlank()) {
                sb.append("Compile output:\n").append(compileOutput).append('\n');
            }
            if (!stdout.isBlank()) {
                sb.append("Stdout:\n").append(stdout).append('\n');
            }
            if (!stderr.isBlank()) {
                sb.append("Stderr:\n").append(stderr).append('\n');
            }
            return sb.toString().trim();
        }
    }

    private record Judge0Request(
            @JsonProperty("source_code") String sourceCode,
            @JsonProperty("language_id") int languageId,
            String stdin) {
    }

    private record Judge0Response(
            String stdout,
            String stderr,
            @JsonProperty("compile_output") String compileOutput,
            String message,
            Status status,
            String time,
            Integer memory) {

        private record Status(Integer id, String description) {
        }
    }

    private record PistonRequest(String language, String version, List<PistonFile> files,
                                 String stdin, @JsonProperty("run_timeout") int runTimeout) {
    }

    private record PistonFile(String name, String content) {
    }

    private record PistonResponse(String language, String version, Stage compile, Stage run,
                                  String message) {

        private record Stage(String stdout, String stderr, String output, Integer code,
                             String signal) {
        }
    }

    private record WandboxRequest(String code, String compiler, String stdin) {
    }

    private record WandboxResponse(
            String status,
            String signal,
            @JsonProperty("compiler_output") String compilerOutput,
            @JsonProperty("compiler_error") String compilerError,
            @JsonProperty("program_output") String programOutput,
            @JsonProperty("program_error") String programError) {
    }

    private record PaizaCreateRequest(
            @JsonProperty("source_code") String sourceCode,
            String language,
            String input,
            @JsonProperty("api_key") String apiKey) {
    }

    private record PaizaCreateResponse(String id, String status) {
    }

    private record PaizaDetailsResponse(
            String id,
            String status,
            @JsonProperty("build_stdout") String buildStdout,
            @JsonProperty("build_stderr") String buildStderr,
            @JsonProperty("build_result") String buildResult,
            String stdout,
            String stderr,
            String result) {
    }
}
