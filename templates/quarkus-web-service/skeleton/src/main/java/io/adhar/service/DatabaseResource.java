{%- if values.withDatabase %}
package io.adhar.service;

import javax.sql.DataSource;

import jakarta.inject.Inject;

import io.adhar.service.api.DatabaseApi;
import io.adhar.service.api.model.DatabaseStatus;

/** {@code GET /db}: whether this replica can query its PostgreSQL. */
public class DatabaseResource implements DatabaseApi {

    @Inject
    DataSource dataSource;

    @Override
    public DatabaseStatus db() {
        try (var conn = dataSource.getConnection();
             var st = conn.createStatement();
             var rs = st.executeQuery("SELECT now()")) {
            rs.next();
            return new DatabaseStatus().db(DatabaseStatus.DbEnum.OK).now(rs.getString(1));
        } catch (Exception e) {
            return new DatabaseStatus().db(DatabaseStatus.DbEnum.ERROR).error(e.getMessage());
        }
    }
}
{%- endif %}
