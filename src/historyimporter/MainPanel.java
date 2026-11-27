package historyimporter;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

class MainPanel extends JPanel {

    static class Entry {
        int id;
        Long time;
        String method, host, path, status, mime, source, comment, url;
        int length;
        byte[] req, resp;
    }

    static class HistModel extends AbstractTableModel {
        final List<Entry> rows = new ArrayList<>();
        private final String[] cols = {"#", "Time", "Method", "Host", "Path", "Status", "Len", "MIME", "Source"};
        private final Class<?>[] types = {Integer.class, Long.class, String.class, String.class, String.class,
                String.class, Integer.class, String.class, String.class};

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Class<?> getColumnClass(int c) { return types[c]; }
        @Override public boolean isCellEditable(int r, int c) { return false; }
        @Override public Object getValueAt(int r, int c) {
            Entry e = rows.get(r);
            return switch (c) {
                case 0 -> e.id;
                case 1 -> e.time;
                case 2 -> e.method;
                case 3 -> e.host;
                case 4 -> e.path;
                case 5 -> e.status;
                case 6 -> e.length;
                case 7 -> e.mime;
                case 8 -> e.source;
                default -> "";
            };
        }
    }

    private final MontoyaApi api;
    private final HistModel model = new HistModel();
    private final JTable table = new JTable(model);
    private final HttpRequestEditor reqEditor;
    private final HttpResponseEditor respEditor;
    private final JLabel countLabel = new JLabel("0 items");
    private final JCheckBox dedupeBox = new JCheckBox("Skip exact duplicate requests", true);
    private final Set<String> seenReq = new HashSet<>();
    private int nextId = 1;
    private final JPanel bottomPanel = new JPanel(new BorderLayout());

    MainPanel(MontoyaApi api) {
        this.api = api;
        setLayout(new BorderLayout(4, 4));

        reqEditor = api.userInterface().createHttpRequestEditor();
        respEditor = api.userInterface().createHttpResponseEditor();

        JButton importBtn = new JButton("Import XML...");
        importBtn.addActionListener(e -> onImport());
        JButton clearBtn = new JButton("Clear all");
        clearBtn.addActionListener(e -> onClear());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(importBtn);
        top.add(clearBtn);
        top.add(dedupeBox);
        top.add(new JLabel("Editor layout:"));
        JComboBox<String> editorLayoutBox = new JComboBox<>(new String[]{"Tabs", "Horizontal", "Vertical"});
        editorLayoutBox.addActionListener(e -> setEditorLayout(editorLayoutBox.getSelectedIndex()));
        top.add(editorLayoutBox);
        top.add(countLabel);

        JScrollPane tableScroll = new JScrollPane(table);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, bottomPanel);
        split.setResizeWeight(0.55);
        SwingUtilities.invokeLater(() -> split.setDividerLocation(0.55));

        add(top, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        setEditorLayout(0);
        setupTable();
        setupSelection();
        setupPopup();
    }

    private void setEditorLayout(int mode) {
        bottomPanel.removeAll();
        if (mode == 0) {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Request", reqEditor.uiComponent());
            tabs.addTab("Response", respEditor.uiComponent());
            bottomPanel.add(tabs, BorderLayout.CENTER);
        } else {
            int orient = mode == 1 ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT;
            JSplitPane sp = new JSplitPane(orient, reqEditor.uiComponent(), respEditor.uiComponent());
            sp.setResizeWeight(0.5);
            SwingUtilities.invokeLater(() -> sp.setDividerLocation(0.5));
            bottomPanel.add(sp, BorderLayout.CENTER);
        }
        bottomPanel.revalidate();
        bottomPanel.repaint();
    }

    private void setupTable() {
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        int[] w = {50, 150, 70, 220, 380, 55, 70, 110, 140};
        for (int i = 0; i < w.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(w[i]);
        }
        table.getColumnModel().getColumn(1).setCellRenderer(new DefaultTableCellRenderer() {
            private final SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean sel,
                                                                     boolean foc, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, foc, row, col);
                setText(value == null ? "(unknown time)" : df.format(new Date((Long) value)));
                return c;
            }
        });

        TableRowSorter<HistModel> sorter = new TableRowSorter<>(model);
        sorter.setComparator(1, (a, b) -> {
            long x = a == null ? Long.MAX_VALUE : (Long) a;
            long y = b == null ? Long.MAX_VALUE : (Long) b;
            return Long.compare(x, y);
        });
        sorter.setSortKeys(List.of(new RowSorter.SortKey(1, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);
    }

    private void setupSelection() {
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            Entry en = selected();
            if (en == null) return;
            showEntry(en);
        });
    }

    private void showEntry(Entry en) {
        try {
            reqEditor.setRequest(HttpRequest.httpRequest(ByteArray.byteArray(en.req)));
            byte[] resp = en.resp == null ? new byte[0] : en.resp;
            respEditor.setResponse(HttpResponse.httpResponse(ByteArray.byteArray(resp)));
        } catch (Exception ex) {
            api.logging().logToOutput("render error: " + ex);
        }
    }

    private void setupPopup() {
        JPopupMenu pm = new JPopupMenu();
        pm.add(menuItem("Send to Repeater", e -> sendRepeater()));
        pm.add(menuItem("Send to Intruder", e -> sendIntruder()));
        pm.addSeparator();
        pm.add(menuItem("Copy URL", e -> copyUrl()));
        pm.add(menuItem("Copy raw request", e -> copyRawRequest()));
        table.setComponentPopupMenu(pm);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { selectUnderCursor(e); }
            @Override public void mouseReleased(MouseEvent e) { selectUnderCursor(e); }
            private void selectUnderCursor(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    int vr = table.rowAtPoint(e.getPoint());
                    if (vr >= 0 && !table.isRowSelected(vr)) table.setRowSelectionInterval(vr, vr);
                }
            }
        });
    }

    private JMenuItem menuItem(String label, java.util.function.Consumer<ActionEvent> action) {
        JMenuItem mi = new JMenuItem(label);
        mi.addActionListener(action::accept);
        return mi;
    }

    private Entry selected() {
        int vr = table.getSelectedRow();
        if (vr < 0) return null;
        int mr = table.convertRowIndexToModel(vr);
        if (mr < 0 || mr >= model.rows.size()) return null;
        return model.rows.get(mr);
    }

    private void sendRepeater() {
        Entry en = selected();
        if (en == null) return;
        try {
            api.repeater().sendToRepeater(HttpRequest.httpRequest(ByteArray.byteArray(en.req)));
        } catch (Exception ex) {
            api.logging().logToError("send to repeater failed: " + ex);
        }
    }

    private void sendIntruder() {
        Entry en = selected();
        if (en == null) return;
        try {
            api.intruder().sendToIntruder(HttpRequest.httpRequest(ByteArray.byteArray(en.req)));
        } catch (Exception ex) {
            api.logging().logToError("send to intruder failed: " + ex);
        }
    }

    private void copyUrl() {
        Entry en = selected();
        if (en == null) return;
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(en.url), null);
    }

    private void copyRawRequest() {
        Entry en = selected();
        if (en == null) return;
        String raw = new String(en.req, StandardCharsets.ISO_8859_1);
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(raw), null);
    }

    private void onImport() {
        JFileChooser fc = new JFileChooser();
        fc.setMultiSelectionEnabled(true);
        fc.setDialogTitle("Select Burp 'Save items' XML files");
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        int before = model.rows.size();
        for (File f : fc.getSelectedFiles()) {
            try {
                importFile(f);
            } catch (Exception ex) {
                api.logging().logToError("import " + f.getName() + " failed: " + ex);
                JOptionPane.showMessageDialog(this, "Gagal import " + f.getName() + ":\n" + ex,
                        "Import error", JOptionPane.ERROR_MESSAGE);
            }
        }
        model.fireTableDataChanged();
        updateCount();
        api.logging().logToOutput("imported " + (model.rows.size() - before) + " items");
    }

    private void onClear() {
        if (model.rows.isEmpty()) return;
        int ok = JOptionPane.showConfirmDialog(this, "Clear semua imported history?",
                "Confirm", JOptionPane.OK_CANCEL_OPTION);
        if (ok == JOptionPane.OK_OPTION) {
            model.rows.clear();
            seenReq.clear();
            model.fireTableDataChanged();
            updateCount();
        }
    }

    private void updateCount() {
        countLabel.setText(model.rows.size() + " items");
    }

    private void importFile(File f) throws Exception {
        long batchTime = -1;
        XMLInputFactory xif = XMLInputFactory.newFactory();
        xif.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        xif.setProperty(XMLInputFactory.IS_COALESCING, true);
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            XMLStreamReader r = xif.createXMLStreamReader(in);
            while (r.hasNext()) {
                int ev = r.next();
                if (ev != XMLStreamConstants.START_ELEMENT) continue;
                String name = r.getLocalName();
                if ("items".equals(name)) {
                    batchTime = parseExportTime(r.getAttributeValue(null, "exportTime"));
                } else if ("item".equals(name)) {
                    parseItem(r, batchTime, f.getName());
                }
            }
            r.close();
        }
    }

    private void parseItem(XMLStreamReader r, long batchTime, String source) throws XMLStreamException {
        String url = "", host = "", method = "", path = "", status = "", mime = "", comment = "", lenS = "";
        byte[] req = null, resp = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.END_ELEMENT && "item".equals(r.getLocalName())) break;
            if (ev != XMLStreamConstants.START_ELEMENT) continue;
            switch (r.getLocalName()) {
                case "url" -> url = r.getElementText();
                case "host" -> host = r.getElementText();
                case "method" -> method = r.getElementText();
                case "path" -> path = r.getElementText();
                case "status" -> status = r.getElementText();
                case "responselength" -> lenS = r.getElementText();
                case "mimetype" -> mime = r.getElementText();
                case "comment" -> comment = r.getElementText();
                case "request" -> req = readContent(r);
                case "response" -> resp = readContent(r);
                default -> r.getElementText();
            }
        }
        if (req == null || req.length == 0) return;

        if (dedupeBox.isSelected()) {
            try {
                if (!seenReq.add(sha256(req))) return;
            } catch (Exception ex) {
                api.logging().logToOutput("hash error: " + ex);
            }
        }

        Entry e = new Entry();
        e.id = nextId++;
        e.time = batchTime >= 0 ? batchTime : null;
        e.method = method;
        e.host = host;
        e.path = path.isEmpty() ? url : path;
        e.status = status;
        try { e.length = Integer.parseInt(lenS.trim()); } catch (NumberFormatException ignored) { e.length = 0; }
        e.mime = mime;
        e.source = source;
        e.comment = comment;
        e.url = url;
        e.req = req;
        e.resp = resp;
        model.rows.add(e);
    }

    private byte[] readContent(XMLStreamReader r) throws XMLStreamException {
        String b64 = r.getAttributeValue(null, "base64");
        String text = r.getElementText();
        if (text == null || text.isEmpty()) return new byte[0];
        if ("true".equals(b64)) {
            return Base64.getMimeDecoder().decode(text.replaceAll("\\s", ""));
        }
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    private long parseExportTime(String s) {
        if (s == null || s.isBlank()) return -1;
        String[] pats = {
                "EEE MMM dd HH:mm:ss zzz yyyy",
                "EEE MMM dd HH:mm:ss yyyy",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd HH:mm:ss"
        };
        for (String p : pats) {
            try {
                SimpleDateFormat df = new SimpleDateFormat(p, Locale.ENGLISH);
                df.setLenient(true);
                Date d = df.parse(s.trim());
                if (d != null) return d.getTime();
            } catch (Exception ignored) { }
        }
        return -1;
    }

    private String sha256(byte[] b) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest(b)) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
