package com.embro.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spec: User flow, server endpoints, login; edge cases for uploads; acceptance test T8 (re-check).
 * Needs PostgreSQL: SPRING_DATASOURCE_URL, default jdbc:postgresql://localhost:5432/embro_test.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ServerTest {

    private static final String PASSWORD = "test-pass-123";
    private static final ObjectMapper JSON = new ObjectMapper();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws java.io.IOException {
        Path dir = tempDir();
        String url = System.getenv().getOrDefault("SPRING_DATASOURCE_URL", "jdbc:postgresql://localhost:5432/embro_test");
        r.add("spring.datasource.url", () -> url);
        r.add("app.storage-dir", dir::toString);
        r.add("app.user.name", () -> "pp");
        r.add("app.user.password-hash", () -> new BCryptPasswordEncoder().encode(PASSWORD));
    }

    private static Path temp;

    private static Path tempDir() throws java.io.IOException {
        if (temp == null) {
            temp = Files.createTempDirectory("embro-files");
        }
        return temp;
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient db;

    private MockHttpSession session;

    @BeforeEach
    void signIn() throws Exception {
        db.sql("delete from design_file").update();
        db.sql("delete from machine_profile").update();
        session = (MockHttpSession) mvc.perform(post("/api/login").param("username", "pp").param("password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }

    // ---- login -----------------------------------------------------------------------------

    @Test
    void withoutSignInEverythingIs401() throws Exception {
        mvc.perform(get("/api/files")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Please sign in."));
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        mvc.perform(post("/api/login").param("username", "pp").param("password", "nope"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("Wrong name or password."));
    }

    @Test
    void signedInUserIsKnown() throws Exception {
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("pp"));
    }

    @Test
    void changesNeedTheCsrfToken() throws Exception {
        mvc.perform(multipart("/api/files").file(dst("dotart")).session(session)).andExpect(status().isForbidden());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        mvc.perform(post("/api/logout").session(session).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
    }

    // ---- upload and open -------------------------------------------------------------------

    @Test
    void uploadChecksAndSavesTheFile() throws Exception {
        JsonNode v = upload(dst("test_faults"), null);
        assertThat(v.get("name").asText()).isEqualTo("test_faults.dst");
        assertThat(v.get("result").asText()).isEqualTo("FAIL");
        assertThat(v.get("errors").asInt()).isEqualTo(6);
        assertThat(v.get("summary").get("colorChanges").asInt()).isEqualTo(4);
        assertThat(v.get("stops")).hasSize(5);
        assertThat(v.get("stops").get(0).get("guessed").asBoolean()).isTrue();
        assertThat(v.get("alerts").get(0).get("severity").asText()).isEqualTo("ERROR");

        String id = v.get("id").asText();
        JsonNode list = json(mvc.perform(get("/api/files").session(session)).andExpect(status().isOk()).andReturn());
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("result").asText()).isEqualTo("FAIL");
        JsonNode again = json(mvc.perform(get("/api/files/" + id).session(session)).andExpect(status().isOk()).andReturn());
        assertThat(again.get("alerts")).hasSize(v.get("alerts").size());
    }

    @Test
    void notADstIsRefusedWithAPlainMessageAndNothingSaved() throws Exception {
        MockMultipartFile pes = new MockMultipartFile("file", "x.dst", "application/octet-stream",
                Arrays.copyOf("#PES0001".getBytes(), 2000));
        mvc.perform(multipart("/api/files").file(pes).session(session).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This isn't a DST file: it doesn't start with a DST header (it looks like a PES file)."));
        assertThat(db.sql("select count(*) from design_file").query(Integer.class).single()).isZero();
    }

    @Test
    void sameNameUploadedAgainIsKeptAsTwo() throws Exception {
        upload(dst("dotart"), null);
        JsonNode second = upload(dst("dotart"), null);
        assertThat(second.get("name").asText()).isEqualTo("dotart (2).dst");
        assertThat(upload(dst("dotart"), null).get("name").asText()).isEqualTo("dotart (3).dst");
    }

    @Test
    void pathsInFileNamesAreDropped() throws Exception {
        MockMultipartFile f = new MockMultipartFile("file", "C:\\designs\\new\\border.dst", "application/octet-stream", bytes("dotart"));
        assertThat(upload(f, null).get("name").asText()).isEqualTo("border.dst");
    }

    @Test
    void unknownFileIs404() throws Exception {
        mvc.perform(get("/api/files/00000000-0000-0000-0000-000000000000").session(session))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("No saved file with that id."));
    }

    @Test
    void stitchesComeAsCompactBinary() throws Exception {
        JsonNode v = upload(dst("test_faults"), null);
        byte[] data = mvc.perform(get("/api/files/" + v.get("id").asText() + "/stitches").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        assertThat(new String(data, 0, 4)).isEqualTo("EMB1");
        int count = b.getInt(4);
        assertThat(count).isEqualTo(v.get("events").asInt());
        assertThat(data).hasSize(8 + count * 12);
    }

    // ---- profiles and re-check (T8) ---------------------------------------------------------

    @Test
    void changingTheMachineProfileReRunsTheChecks() throws Exception {
        JsonNode v = upload(dst("dotart"), null);
        assertThat(checkState(v, "C3")).isEqualTo("NOT_RUN");
        long narrow = profile("Narrow", 150);
        JsonNode r = json(mvc.perform(post("/api/files/" + v.get("id").asText() + "/check").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"profileId\":" + narrow + ",\"fabric\":\"Georgette\"}"))
                .andExpect(status().isOk()).andReturn());
        assertThat(checkState(r, "C3")).isEqualTo("ALERTS");
        assertThat(r.get("result").asText()).isEqualTo("FAIL");
        assertThat(r.get("profileName").asText()).isEqualTo("Narrow");
        assertThat(r.get("fabric").asText()).isEqualTo("Georgette");
        JsonNode list = json(mvc.perform(get("/api/files").session(session)).andReturn());
        assertThat(list.get(0).get("result").asText()).isEqualTo("FAIL");
    }

    @Test
    void uploadWithAProfileChecksMachineFitStraightAway() throws Exception {
        long wide = profile("Wide", 300);
        JsonNode v = upload(dst("dotart"), wide);
        assertThat(checkState(v, "C3")).isEqualTo("PASSED");
        assertThat(v.get("result").asText()).isEqualTo("PASS");
    }

    @Test
    void badProfilesAreRefused() throws Exception {
        mvc.perform(post("/api/profiles").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson("Bad", 300).replace("\"needles\":9", "\"needles\":0")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("needles must be at least 1 and sequin needles between 0 and needles"));
        profile("Twice", 300);
        mvc.perform(post("/api/profiles").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson("Twice", 300)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("A machine profile called \"Twice\" already exists."));
        mvc.perform(post("/api/profiles").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson(" ", 300)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Give the machine profile a name."));
        mvc.perform(get("/api/profiles").session(session)).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void unknownProfileIs404() throws Exception {
        MockMultipartFile f = dst("dotart");
        mvc.perform(multipart("/api/files").file(f).param("profileId", "999999").session(session).with(csrf()))
                .andExpect(status().isNotFound());
    }

    // ---- colours ---------------------------------------------------------------------------

    @Test
    void threadColoursAreSavedAndUsedByTheChecks() throws Exception {
        JsonNode v = upload(dst("test_faults"), null);
        String id = v.get("id").asText();
        String body = """
                {"colors":[{"color":"#c89b3c","name":"Gold"},{"color":"#2F6B35","name":"Green"},
                 {"color":"#2F6B35","name":"Green"},{"color":"#E07A2E","name":"Orange"},{"color":"#D9628F","name":"Pink"}],
                 "sequinStops":[4]}""";
        JsonNode r = json(mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn());
        assertThat(r.get("stops").get(0).get("color").asText()).isEqualTo("#C89B3C");
        assertThat(r.get("stops").get(0).get("guessed").asBoolean()).isFalse();
        assertThat(r.get("stops").get(4).get("sequin").asBoolean()).isTrue();
        // stops 2 and 3 now share a colour: C11 can check repeats
        assertThat(r.get("statuses").toString()).contains("No empty or repeated colour stops");
        // only sequin stops sent: colours are kept
        JsonNode k = json(mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"sequinStops\":[]}")).andExpect(status().isOk()).andReturn());
        assertThat(k.get("stops").get(0).get("name").asText()).isEqualTo("Gold");
        assertThat(k.get("stops").get(4).get("sequin").asBoolean()).isFalse();
    }

    @Test
    void guessedColoursDontCountAsKnown() throws Exception {
        String id = upload(dst("test_faults"), null).get("id").asText();
        String body = """
                {"colors":[{"color":"#C89B3C","name":"Gold"},{"color":"#2F6B35","name":"Colour 2","guessed":true},
                 {"color":"#2F6B35","name":"Colour 3","guessed":true},{"color":"#E07A2E","name":"Colour 4","guessed":true},
                 {"color":"#D9628F","name":"Colour 5","guessed":true}]}""";
        JsonNode r = json(mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn());
        assertThat(r.get("stops").get(0).get("guessed").asBoolean()).isFalse();
        assertThat(r.get("stops").get(1).get("guessed").asBoolean()).isTrue();
        assertThat(r.get("statuses").toString()).contains("set thread colours to check repeats");
    }

    @Test
    void wrongColourListsAreRefused() throws Exception {
        String id = upload(dst("test_faults"), null).get("id").asText();
        mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"colors\":[{\"color\":\"#C89B3C\",\"name\":\"Gold\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This file has 5 colour stops; send one thread for each."));
        mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sequinStops\":[9]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Sequin stop 10 doesn't exist; this file has 5 colour stops."));
        String badColour = "{\"colors\":[" + "{\"color\":\"gold\",\"name\":\"Gold\"},".repeat(4) + "{\"color\":\"gold\",\"name\":\"Gold\"}]}";
        mvc.perform(put("/api/files/" + id + "/colors").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(badColour))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Thread colour must look like #C89B3C."));
    }

    // ---- production sheet (spec: Production sheet PDF, T9) ----------------------------------

    @Test
    void traderSheetDownloadsAsAPdfAndIsLogged() throws Exception {
        String id = upload(dst("dotart"), profile("Machine A", 300)).get("id").asText();
        MvcResult r = mvc.perform(post("/api/files/" + id + "/sheet").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"trader\",\"traderId\":\" T-0042 \"}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(r.getResponse().getContentType()).isEqualTo("application/pdf");
        assertThat(r.getResponse().getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=\"dotart_" + java.time.LocalDate.now() + "_trader.pdf\"");
        byte[] pdf = r.getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        JsonNode log = json(mvc.perform(get("/api/files/" + id + "/exports").session(session)).andExpect(status().isOk()).andReturn());
        assertThat(log).hasSize(1);
        assertThat(log.get(0).get("version").asText()).isEqualTo("TRADER");
        assertThat(log.get(0).get("traderId").asText()).isEqualTo("T-0042");
    }

    @Test
    void failingFilesGetOnlyTheFullSheet() throws Exception {
        String id = upload(dst("test_faults"), null).get("id").asText();
        mvc.perform(post("/api/files/" + id + "/sheet").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"trader\",\"traderId\":\"T-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This file fails the checks, so it can't go to a trader. "
                        + "Fix the errors first, or export the full version for sampling."));
        mvc.perform(post("/api/files/" + id + "/sheet").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"full\"}"))
                .andExpect(status().isOk());
        JsonNode log = json(mvc.perform(get("/api/files/" + id + "/exports").session(session)).andReturn());
        assertThat(log).hasSize(1);
        assertThat(log.get(0).get("version").asText()).isEqualTo("FULL");
        assertThat(log.get(0).get("traderId").isNull()).isTrue();
    }

    @Test
    void sheetRequestsAreChecked() throws Exception {
        String id = upload(dst("dotart"), null).get("id").asText();
        mvc.perform(post("/api/files/" + id + "/sheet").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"trader\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Enter the trader's ID for the trader version."));
        mvc.perform(post("/api/files/" + id + "/sheet").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"poster\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Choose the trader or the full version."));
        mvc.perform(get("/api/files/00000000-0000-0000-0000-000000000000/exports").session(session))
                .andExpect(status().isNotFound());
    }

    // ---- helpers ---------------------------------------------------------------------------

    private JsonNode upload(MockMultipartFile f, Long profileId) throws Exception {
        var req = multipart("/api/files").file(f).session(session).with(csrf());
        if (profileId != null) {
            req.param("profileId", String.valueOf(profileId));
        }
        return json(mvc.perform(req).andExpect(status().isCreated()).andReturn());
    }

    private long profile(String name, double interval) throws Exception {
        return json(mvc.perform(post("/api/profiles").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(profileJson(name, interval)))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
    }

    private static String profileJson(String name, double interval) {
        return "{\"name\":\"" + name + "\",\"heads\":20,\"headIntervalMm\":" + interval
                + ",\"needles\":9,\"sequinNeedles\":1,\"frameTravelXMm\":400,\"frameTravelYMm\":500,\"trimJumps\":3}";
    }

    private static String checkState(JsonNode view, String check) {
        for (JsonNode s : view.get("statuses")) {
            if (s.get("check").asText().equals(check)) {
                return s.get("state").asText();
            }
        }
        throw new AssertionError("no status for " + check);
    }

    private static JsonNode json(MvcResult r) throws Exception {
        return JSON.readTree(r.getResponse().getContentAsString());
    }

    private MockMultipartFile dst(String name) throws Exception {
        return new MockMultipartFile("file", name + ".dst", "application/octet-stream", bytes(name));
    }

    private byte[] bytes(String name) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/samples/" + name + ".dst")) {
            return in.readAllBytes();
        }
    }
}
