package org.example.tests;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/**
 * REST Assured automated tests for the first 5 endpoints of Vektor Observability API:
 * 1. GET  /api/health
 * 2. GET  /api/metrics
 * 3. GET  /api/traces
 * 4. GET  /api/traces/{traceId}
 * 5. POST /api/reset
 */
public class SystemEndpointsTest extends ApiBaseTest {

    // =========================================================================
    // Endpoint 1: GET /api/health
    // =========================================================================

    @Test(description = "Verify GET /api/health returns HTTP 200 and UP status with correct service info")
    public void testHealthCheckSuccess() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/health")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("status", equalTo("UP"))
                .body("service", equalTo("Vektor Observability REST API"))
                .body("version", equalTo("2.4.0"));
    }

    @Test(description = "Verify GET /api/health returns platform counters and uptime")
    public void testHealthCheckCountersAndUptime() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/health")
        .then()
                .statusCode(200)
                .body("uptimeSec", greaterThanOrEqualTo(0))
                .body("counts", notNullValue())
                .body("counts.services", greaterThanOrEqualTo(0))
                .body("counts.deployments", greaterThanOrEqualTo(0))
                .body("counts.incidents", greaterThanOrEqualTo(0))
                .body("counts.openIncidents", greaterThanOrEqualTo(0))
                .body("counts.files", greaterThanOrEqualTo(0));
    }

    // =========================================================================
    // Endpoint 2: GET /api/metrics
    // =========================================================================

    @Test(description = "Verify GET /api/metrics returns live platform telemetry metrics")
    public void testGetMetricsSuccess() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/metrics")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("avgLatencyMs", notNullValue())
                .body("serviceCount", greaterThanOrEqualTo(0))
                .body("passRatePct", allOf(greaterThanOrEqualTo(0.0f), lessThanOrEqualTo(100.0f)))
                .body("totalRequests", greaterThanOrEqualTo(0))
                .body("openIncidents", greaterThanOrEqualTo(0));
    }

    @Test(description = "Verify GET /api/metrics includes statusBuckets for HTTP status distributions")
    public void testGetMetricsStatusBuckets() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/metrics")
        .then()
                .statusCode(200)
                .body("statusBuckets", notNullValue())
                .body("statusBuckets.'2xx'", greaterThanOrEqualTo(0))
                .body("statusBuckets.'4xx'", greaterThanOrEqualTo(0))
                .body("statusBuckets.'5xx'", greaterThanOrEqualTo(0));
    }

    // =========================================================================
    // Endpoint 3: GET /api/traces
    // =========================================================================

    @Test(description = "Verify GET /api/traces returns list of recent distributed traces")
    public void testGetTracesDefault() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/traces")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("items", notNullValue())
                .body("items.size()", greaterThan(0))
                .body("items[0].traceId", notNullValue())
                .body("items[0].endpoint", notNullValue())
                .body("items[0].status", is(oneOf("PASS", "WARN", "FAIL")))
                .body("items[0].statusCode", notNullValue());
    }

    @Test(description = "Verify GET /api/traces with limit query parameter restricts result size")
    public void testGetTracesWithLimit() {
        int limit = 3;
        given()
                .spec(requestSpec)
                .queryParam("limit", limit)
        .when()
                .get("/api/traces")
        .then()
                .statusCode(200)
                .body("items.size()", lessThanOrEqualTo(limit));
    }

    @Test(description = "Verify GET /api/traces with status filter returns only matching traces")
    public void testGetTracesFilteredByStatus() {
        String filterStatus = "PASS";
        given()
                .spec(requestSpec)
                .queryParam("status", filterStatus)
        .when()
                .get("/api/traces")
        .then()
                .statusCode(200)
                .body("items.status", everyItem(equalTo(filterStatus)));
    }

    // =========================================================================
    // Endpoint 4: GET /api/traces/{traceId}
    // =========================================================================

    @Test(description = "Verify GET /api/traces/{traceId} returns trace details with spans waterfall")
    public void testGetTraceByIdSuccess() {
        // Step 1: Fetch an existing traceId from /api/traces
        Response traceListResponse = given()
                .spec(requestSpec)
                .queryParam("limit", 1)
        .when()
                .get("/api/traces")
        .then()
                .statusCode(200)
                .extract().response();

        List<String> traceIds = traceListResponse.jsonPath().getList("items.traceId");
        Assert.assertFalse(traceIds.isEmpty(), "Expected at least one traceId to exist");
        String existingTraceId = traceIds.get(0);

        // Step 2: Query GET /api/traces/{traceId}
        given()
                .spec(requestSpec)
                .pathParam("traceId", existingTraceId)
        .when()
                .get("/api/traces/{traceId}")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("traceId", equalTo(existingTraceId))
                .body("endpoint", notNullValue())
                .body("status", is(oneOf("PASS", "WARN", "FAIL")))
                .body("statusCode", notNullValue())
                .body("spans", notNullValue())
                .body("spans.size()", greaterThan(0))
                .body("spans[0].name", notNullValue())
                .body("spans[0].durationMs", greaterThanOrEqualTo(0));
    }

    @Test(description = "Verify GET /api/traces/{traceId} with non-existent ID returns HTTP 404")
    public void testGetTraceByIdNotFound() {
        String nonExistentTraceId = "tr_non_existent_999999";

        given()
                .spec(requestSpec)
                .pathParam("traceId", nonExistentTraceId)
        .when()
                .get("/api/traces/{traceId}")
        .then()
                .statusCode(404)
                .contentType(ContentType.JSON)
                .body("error", equalTo("Trace not found"))
                .body("traceId", equalTo(nonExistentTraceId));
    }

    // =========================================================================
    // Endpoint 5: POST /api/reset
    // =========================================================================

    @Test(description = "Verify POST /api/reset resets in-memory data to seed state")
    public void testResetStateSuccess() {
        given()
                .spec(requestSpec)
        .when()
                .post("/api/reset")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body("reset", equalTo(true))
                .body("message", containsString("restored to seed state"));
    }
}
