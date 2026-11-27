package historyimporter;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;

public class HistoryImporterExtension implements BurpExtension {
    @Override
    public void initialize(MontoyaApi api) {
        api.extension().setName("History Importer");
        MainPanel panel = new MainPanel(api);
        api.userInterface().registerSuiteTab("History Importer", panel);
        api.logging().logToOutput("History Importer loaded. Import Burp HTTP history via 'Save items' XML.");
    }
}
