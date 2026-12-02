package com.simulator;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONException;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiSnapshotTest {

  private static final Path SNAPSHOT = Path.of("docs/api/openapi.json");

  @Autowired private MockMvc mockMvc;

  @Test
  void openapi_snapshot_matches_controllers() throws Exception {
    String actual = fetchOpenApi();

    if (Boolean.parseBoolean(System.getenv("OPENAPI_UPDATE"))) {
      Files.createDirectories(SNAPSHOT.getParent());
      Files.writeString(SNAPSHOT, actual, StandardCharsets.UTF_8);
      return;
    }

    if (!Files.exists(SNAPSHOT)) {
      throw new AssertionError("Falta " + SNAPSHOT + ". Ejecuta ./scripts/api-docs.sh");
    }

    assertSameContract(Files.readString(SNAPSHOT, StandardCharsets.UTF_8), actual);
  }

  private String fetchOpenApi() throws Exception {
    return mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString(StandardCharsets.UTF_8);
  }

  private void assertSameContract(String expected, String actual) throws JSONException {
    try {
      JSONAssert.assertEquals(expected, actual, true);
    } catch (AssertionError e) {
      throw new AssertionError(
          "El contrato cambió. Ejecuta ./scripts/api-docs.sh y revisa el diff.", e);
    }
  }
}
