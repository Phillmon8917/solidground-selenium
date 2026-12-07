package io.github.phillmon.selenium.db;

import java.util.List;

/** What a stored procedure or function returned: its return value, output parameters, result sets and update counts. */
public final class ProcedureResult {
    private final Object returnValue;
    private final List<Object> outs;
    private final List<QueryResult> resultSets;
    private final List<Integer> updateCounts;

    ProcedureResult(Object returnValue, List<Object> outs, List<QueryResult> resultSets, List<Integer> updateCounts) {
        this.returnValue = returnValue;
        this.outs = java.util.Collections.unmodifiableList(outs);
        this.resultSets = List.copyOf(resultSets);
        this.updateCounts = List.copyOf(updateCounts);
    }

    /** @return a function's return value, or null for a procedure */
    public Object returnValue() {
        return returnValue;
    }

    /**
     * @param parameterNumber the parameter's position, counting from 1 in the order they were added
     * @return the value read back from an out or in-out parameter
     */
    public Object out(int parameterNumber) {
        if (parameterNumber < 1 || parameterNumber > outs.size()) {
            throw new IndexOutOfBoundsException("Parameter " + parameterNumber + " does not exist; the call had "
                    + outs.size());
        }
        return outs.get(parameterNumber - 1);
    }

    /** @return every result set, in the order the procedure returned them */
    public List<QueryResult> resultSets() {
        return resultSets;
    }

    /** @return the first result set */
    public QueryResult resultSet() {
        if (resultSets.isEmpty()) {
            throw new AssertionError("The procedure returned no result sets");
        }
        return resultSets.get(0);
    }

    /** @return the update counts the procedure reported */
    public List<Integer> updateCounts() {
        return updateCounts;
    }
}
