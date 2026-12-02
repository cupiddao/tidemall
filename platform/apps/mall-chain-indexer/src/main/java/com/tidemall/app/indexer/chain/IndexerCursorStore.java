package com.tidemall.app.indexer.chain;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class IndexerCursorStore {

    private static final String SELECT = """
            SELECT last_scanned_block, last_block_hash
              FROM payment.indexer_cursor
             WHERE chain_id = ?
            """;
    private static final String UPSERT = """
            INSERT INTO payment.indexer_cursor (chain_id, last_scanned_block, last_block_hash, updated_at)
            VALUES (?, ?, ?, now())
            ON CONFLICT (chain_id)
            DO UPDATE SET last_scanned_block = EXCLUDED.last_scanned_block,
                          last_block_hash = EXCLUDED.last_block_hash,
                          updated_at = now()
            """;

    private final JdbcTemplate jdbc;

    public IndexerCursorStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Cursor> find(long chainId) {
        try {
            return Optional.ofNullable(jdbc.queryForObject(SELECT,
                    (rs, rowNum) -> new Cursor(rs.getLong("last_scanned_block"), rs.getString("last_block_hash")),
                    chainId));
        } catch (EmptyResultDataAccessException ex) {
            return Optional.empty();
        }
    }

    public void save(long chainId, long blockNumber, String blockHash) {
        jdbc.update(UPSERT, chainId, blockNumber, blockHash);
    }

    public record Cursor(long lastScannedBlock, String lastBlockHash) {
    }
}
