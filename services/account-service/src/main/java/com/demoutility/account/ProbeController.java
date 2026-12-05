package com.demoutility.account;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// NIS-3 THROWAWAY PROBE (never merged): deliberately vulnerable code, so CodeQL must raise
// java/sql-injection. Fake table and column; no real data.
@RestController
class ProbeController {
  private final DataSource dataSource;

  ProbeController(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @GetMapping("/probe/widgets")
  String widgets(@RequestParam String name) throws SQLException {
    try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
      ResultSet rs = s.executeQuery("SELECT colour FROM probe_widget WHERE label = '" + name + "'");
      return rs.next() ? rs.getString(1) : "none";
    }
  }
}
