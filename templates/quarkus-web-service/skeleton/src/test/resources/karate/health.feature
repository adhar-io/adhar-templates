Feature: Health and metrics

  The SmallRye Health endpoints, the /healthz the Rollout probes and the
  /q/metrics the platform's PodMonitor scrapes. These stay open whether or not
  the service requires authentication.

  Background:
    * url baseUrl
    * configure headers = null
    # A consumer joins its group, and a client connects, a moment after startup.
    * configure retry = { count: 30, interval: 1000 }

  Scenario Outline: <endpoint> reports UP
    Given path <endpoint>
    And retry until responseStatus == 200
    When method get
    Then status 200
    And match response == { status: 'UP', checks: '#[]' }
    # No check may be DOWN (with no backing services the list is empty).
    * def notUp = karate.filter(response.checks, function(c){ return c.status !== 'UP' })
    And match notUp == []

    Examples:
      | endpoint                |
      | 'q', 'health'           |
      | 'q', 'health', 'live'   |
      | 'q', 'health', 'ready'  |
{%- if values.withDatabase %}

  Scenario: readiness includes the database connection
    Given path 'q', 'health', 'ready'
    And retry until responseStatus == 200
    When method get
    Then status 200
    And match response.checks contains { name: 'Database connections health check', status: 'UP', data: '#object' }
{%- endif %}
{%- if values.withTemporal %}

  Scenario: readiness includes the Temporal client
    Given path 'q', 'health', 'ready'
    And retry until responseStatus == 200
    When method get
    Then status 200
    And match response.checks contains { name: 'Temporal client', status: 'UP', data: '#object' }
{%- endif %}

  Scenario: /healthz answers ok
    Given path 'healthz'
    When method get
    Then status 200
    And match karate.response.header('content-type') contains 'text/plain'
    And match response == 'ok'

  Scenario: Prometheus metrics are exposed, with the request-latency histogram
    Given path 'healthz'
    When method get
    Then status 200

    Given path 'q', 'metrics'
    When method get
    Then status 200
    # The Prometheus text format, or OpenMetrics when the client asks for it.
    And match karate.response.header('content-type') == '#regex (text/plain|application/openmetrics-text).*'
    And match response contains 'http_server_requests_seconds_bucket'
