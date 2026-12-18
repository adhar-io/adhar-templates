function fn() {
  // ApiIT launches the packaged application on a free port and hands its
  // address (and, when the service requires authentication, an access token
  // from the Dev Services Keycloak) to Karate.
  var baseUrl = karate.properties['baseUrl'] || 'http://localhost:8080';
  var token = karate.properties['token'];
  if (token) {
    karate.configure('headers', { Authorization: 'Bearer ' + token });
  }
  karate.configure('connectTimeout', 10000);
  karate.configure('readTimeout', 30000);
  return { baseUrl: baseUrl };
}
