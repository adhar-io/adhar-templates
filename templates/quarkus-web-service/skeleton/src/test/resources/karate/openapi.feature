Feature: The API document

  The service serves api/openapi.yaml — the contract the build generates its
  JAX-RS interfaces from — at /q/openapi, with Swagger UI at /q/swagger-ui.
  Both stay open whether or not the service requires authentication.

  Background:
    * url baseUrl
    * configure headers = null

  Scenario: /q/openapi is the committed contract
    Given path 'q', 'openapi'
    And param format = 'json'
    When method get
    Then status 200
    And match response.info.title == '${{ values.name }}'
    And match response.info.version == '0.1.0'
    And match response.paths contains { '/': '#object', '/healthz': '#object', '/q/health': '#object', '/q/metrics': '#object' }
{%- if values.withDatabase %}
    And match response.paths contains { '/db': '#object' }
{%- endif %}
{%- if values.withCache %}
    And match response.paths contains { '/cache/{key}': '#object' }
{%- endif %}
{%- if values.withKafka %}
    And match response.paths contains { '/events': '#object' }
{%- endif %}
{%- if values.withAuth %}
    And match response.components.securitySchemes.bearerAuth contains { type: 'http', scheme: 'bearer' }
{%- endif %}
    # Swagger UI's "Try it out" calls the host serving the document.
    And match response.servers == [{ url: '/' }]

  Scenario: Swagger UI is served
    Given path 'q', 'swagger-ui'
    When method get
    Then status 200
    And match karate.response.header('content-type') contains 'text/html'
