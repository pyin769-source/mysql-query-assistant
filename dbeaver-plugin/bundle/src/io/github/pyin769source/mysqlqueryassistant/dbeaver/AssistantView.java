package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.part.ViewPart;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class AssistantView extends ViewPart {
    public static final String ID =
        "io.github.pyin769source.mysqlqueryassistant.view";
    private static final String DATABASE_NAVIGATOR_VIEW_ID =
        "org.jkiss.dbeaver.core.databaseNavigator";

    private final LocalApiClient client = new LocalApiClient();
    private Text endpointInput;
    private Text goalInput;
    private Text contextInput;
    private Text schemaInput;
    private Text resultOutput;
    private Button importMetadataButton;
    private Button generateButton;
    private Button copyButton;
    private String draftSql;

    @Override
    public void createPartControl(Composite parent) {
        Composite root = new Composite(parent, SWT.NONE);
        root.setLayout(new GridLayout(1, false));
        root.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Label privacyNote = new Label(root, SWT.WRAP);
        privacyNote.setText(
            "Schema can be entered manually or imported from selected Database "
                + "Navigator tables. Import reads only table and column names; it "
                + "never reads table rows."
        );
        privacyNote.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Composite endpointRow = new Composite(root, SWT.NONE);
        endpointRow.setLayout(new GridLayout(2, false));
        endpointRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Label endpointLabel = new Label(endpointRow, SWT.NONE);
        endpointLabel.setText("Local API endpoint");
        endpointInput = new Text(endpointRow, SWT.SINGLE | SWT.BORDER);
        endpointInput.setText(LocalApiClient.DEFAULT_ENDPOINT);
        endpointInput.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        goalInput = addTextArea(root, "Goal", 54);
        contextInput = addTextArea(root, "Optional context (merged into the goal)", 48);
        schemaInput = addTextArea(
            root,
            "Schema JSON (manual or imported; import replaces this field)",
            90
        );

        Composite actions = new Composite(root, SWT.NONE);
        actions.setLayout(new GridLayout(3, false));
        actions.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        importMetadataButton = new Button(actions, SWT.PUSH);
        importMetadataButton.setText("Import selected tables");
        generateButton = new Button(actions, SWT.PUSH);
        generateButton.setText("Generate draft");
        copyButton = new Button(actions, SWT.PUSH);
        copyButton.setText("Copy SQL draft");
        copyButton.setEnabled(false);

        Label resultLabel = new Label(root, SWT.NONE);
        resultLabel.setText("Review result (SQL is never executed)");
        resultOutput = new Text(
            root,
            SWT.MULTI | SWT.BORDER | SWT.WRAP | SWT.V_SCROLL | SWT.READ_ONLY
        );
        GridData resultData = new GridData(SWT.FILL, SWT.FILL, true, true);
        resultData.heightHint = 150;
        resultOutput.setLayoutData(resultData);

        importMetadataButton.addListener(SWT.Selection, event -> importSelectedTables());
        generateButton.addListener(SWT.Selection, event -> generateDraft());
        copyButton.addListener(SWT.Selection, event -> copyDraft());
    }

    private Text addTextArea(Composite parent, String labelText, int height) {
        Label label = new Label(parent, SWT.NONE);
        label.setText(labelText);
        Text text = new Text(parent, SWT.MULTI | SWT.BORDER | SWT.WRAP | SWT.V_SCROLL);
        GridData data = new GridData(SWT.FILL, SWT.FILL, true, false);
        data.heightHint = height;
        text.setLayoutData(data);
        return text;
    }

    private void importSelectedTables() {
        IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
        if (window == null) {
            resultOutput.setText("No active DBeaver workbench window.");
            return;
        }
        ISelection selection = window.getSelectionService()
            .getSelection(DATABASE_NAVIGATOR_VIEW_ID);
        if (!(selection instanceof IStructuredSelection structuredSelection)
            || structuredSelection.isEmpty()) {
            resultOutput.setText(
                "Select one or more table nodes in Database Navigator first."
            );
            return;
        }

        List<Object> selectedNodes = new ArrayList<>();
        for (Object selected : structuredSelection.toList()) {
            selectedNodes.add(selected);
        }
        if (selectedNodes.size() > SchemaJsonSerializer.MAX_SELECTED_TABLES) {
            resultOutput.setText(
                "Select no more than "
                    + SchemaJsonSerializer.MAX_SELECTED_TABLES
                    + " tables at a time."
            );
            return;
        }

        importMetadataButton.setEnabled(false);
        generateButton.setEnabled(false);
        resultOutput.setText(
            "Reading column names for the selected tables only. No rows are read."
        );
        Display display = resultOutput.getDisplay();
        CompletableFuture.supplyAsync(() -> {
            try {
                List<SelectedTableMetadata> metadata =
                    DBeaverSchemaReader.readSelectedTables(selectedNodes);
                return SchemaJsonSerializer.serialize(metadata);
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }).whenComplete((schemaJson, error) -> {
            if (display.isDisposed()) {
                return;
            }
            display.asyncExec(() -> {
                if (resultOutput.isDisposed()) {
                    return;
                }
                importMetadataButton.setEnabled(true);
                generateButton.setEnabled(true);
                if (error != null) {
                    resultOutput.setText(
                        "Could not import selected table metadata: " + rootMessage(error)
                    );
                    return;
                }
                schemaInput.setText(schemaJson);
                resultOutput.setText(
                    "Imported selected table and column names into Schema JSON. "
                        + "Review the selection before generating a draft."
                );
            });
        });
    }

    private void generateDraft() {
        String endpoint = endpointInput.getText();
        String goal = goalInput.getText();
        String context = contextInput.getText();
        String schema = schemaInput.getText();
        draftSql = null;
        copyButton.setEnabled(false);
        generateButton.setEnabled(false);
        resultOutput.setText("Requesting a draft from the local backend. Nothing will be executed.");

        Display display = resultOutput.getDisplay();
        CompletableFuture.supplyAsync(() -> {
            try {
                return client.generate(endpoint, goal, context, schema);
            } catch (Exception error) {
                throw new CompletionException(error);
            }
        }).whenComplete((result, error) -> {
            if (display.isDisposed()) {
                return;
            }
            display.asyncExec(() -> {
                if (resultOutput.isDisposed()) {
                    return;
                }
                generateButton.setEnabled(true);
                if (error != null) {
                    resultOutput.setText("Request failed: " + rootMessage(error));
                    return;
                }
                showResult(result);
            });
        });
    }

    private void showResult(GenerationResult result) {
        if ("clarification".equals(result.getStatus())) {
            resultOutput.setText(
                "Clarification required; no SQL draft was returned.\n\n"
                    + result.getClarification()
            );
            return;
        }
        draftSql = result.getSql();
        copyButton.setEnabled(true);
        StringBuilder text = new StringBuilder("SQL draft (not executed):\n\n")
            .append(draftSql)
            .append("\n\nExplanation:\n")
            .append(result.getExplanation());
        if (!result.getAssumptions().isEmpty()) {
            text.append("\n\nAssumptions:\n");
            for (String assumption : result.getAssumptions()) {
                text.append("- ").append(assumption).append('\n');
            }
        }
        resultOutput.setText(text.toString());
    }

    private void copyDraft() {
        if (draftSql == null) {
            return;
        }
        Clipboard clipboard = new Clipboard(resultOutput.getDisplay());
        try {
            clipboard.setContents(
                new Object[] {draftSql},
                new Transfer[] {TextTransfer.getInstance()}
            );
        } finally {
            clipboard.dispose();
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException) && current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank()
            ? "The local API request could not be completed."
            : message;
    }

    @Override
    public void setFocus() {
        if (goalInput != null && !goalInput.isDisposed()) {
            goalInput.setFocus();
        }
    }
}
