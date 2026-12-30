package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import java.util.List;

public final class GenerationResult {
    private final String status;
    private final String sql;
    private final String explanation;
    private final List<String> assumptions;
    private final String clarification;

    GenerationResult(
        String status,
        String sql,
        String explanation,
        List<String> assumptions,
        String clarification
    ) {
        this.status = status;
        this.sql = sql;
        this.explanation = explanation;
        this.assumptions = List.copyOf(assumptions);
        this.clarification = clarification;
    }

    public String getStatus() {
        return status;
    }

    public String getSql() {
        return sql;
    }

    public String getExplanation() {
        return explanation;
    }

    public List<String> getAssumptions() {
        return assumptions;
    }

    public String getClarification() {
        return clarification;
    }
}
