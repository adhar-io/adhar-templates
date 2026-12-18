package io.adhar.service;

{%- if values.withDatabase %}
import javax.sql.DataSource;
{%- endif %}

import org.springframework.web.bind.annotation.RestController;

{%- if values.withDatabase %}
import io.adhar.service.api.DatabaseApi;
{%- endif %}
import io.adhar.service.api.ServiceApi;
{%- if values.withDatabase %}
import io.adhar.service.api.model.DatabaseError;
import io.adhar.service.api.model.DatabaseOk;
import io.adhar.service.api.model.Db200Response;
{%- endif %}
import io.adhar.service.api.model.ServiceInfo;

/**
 * Implements the operations api/openapi.yaml tags {@code service}{% if values.withDatabase %} and
 * {@code database}{% endif %}. The paths, methods, status codes and types come from the
 * interfaces generated from that file at build time (io.adhar.service.api), so a change
 * to the contract that this class does not follow fails the build.
 */
@RestController
public class HelloController implements ServiceApi{% if values.withDatabase %}, DatabaseApi{% endif %} {

{%- if values.withDatabase %}
    private final DataSource dataSource;

    public HelloController(DataSource dataSource) {
        this.dataSource = dataSource;
    }
{%- endif %}

    @Override
    public ServiceInfo index() {
        return new ServiceInfo("${{ values.name }}", ServiceInfo.StatusEnum.OK);
    }

{%- if values.withDatabase %}

    @Override
    public Db200Response db() {
        try (var conn = dataSource.getConnection();
             var st = conn.createStatement();
             var rs = st.executeQuery("SELECT now()")) {
            rs.next();
            return new DatabaseOk(DatabaseOk.DbEnum.OK, rs.getString(1));
        } catch (Exception e) {
            return new DatabaseError(DatabaseError.DbEnum.ERROR, e.getMessage());
        }
    }
{%- endif %}
}
