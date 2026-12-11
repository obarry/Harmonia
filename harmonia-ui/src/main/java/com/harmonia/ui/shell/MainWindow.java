package com.harmonia.ui.shell;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.prefs.Preferences;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import com.harmonia.app.BankNotStoredException;
import com.harmonia.app.DeviceSession;
import com.harmonia.app.LibraryStore;
import com.harmonia.app.LibrarySync;
import com.harmonia.app.SoundLibrary;
import com.harmonia.midi.MidiBytes;
import com.harmonia.midi.MidiConnection;
import com.harmonia.ui.EditorSection;
import com.harmonia.ui.editor.EditorView;
import com.harmonia.ui.editor.KnobFactory;
import com.harmonia.ui.editor.PatchEditorPanel;
import com.harmonia.ui.editor.EffectsEditorPanel;
import com.harmonia.ui.editor.PerformanceEditorPanel;
import com.harmonia.ui.editor.PlaceholderEditor;
import com.harmonia.ui.mock.MockParameter;
import com.harmonia.ui.shell.MidiMonitorPanel.Direction;
import com.harmonia.ui.widget.Knob;
import com.harmonia.ui.widget.PianoKeyboard;
import com.harmonia.ui.widget.ScrollableArea;
import com.harmonia.wavestation.device.WavestationDevice;
import com.harmonia.wavestation.model.Dumps;
import com.harmonia.wavestation.model.Part;
import com.harmonia.wavestation.model.PartField;
import com.harmonia.wavestation.model.Patch;
import com.harmonia.wavestation.model.Performance;
import com.harmonia.wavestation.model.PerformanceEffects;
import com.harmonia.wavestation.model.SystemSetup;
import com.harmonia.wavestation.param.Parameter;
import com.harmonia.wavestation.sysex.MessageType;
import com.harmonia.wavestation.sysex.WavestationBank;
import com.harmonia.wavestation.sysex.WavestationSysex;

/**
 * Main window of Harmonia: assembles the front panel, the navigation bars, the librarian, the
 * editors, the inspector, the MIDI monitor, the keyboard and the status bar, and implements the
 * navigation logic of the Wavestation SR (sections, pages, EDIT "stairways", +1/-1).
 * <p>
 * Phase 2: when a device is connected ({@link DeviceSession}), knob changes are sent as SysEx
 * parameter changes, notes are played on the device, Get / Send / Write talk to it and the MIDI
 * monitor shows the real traffic. Without a device, the monitor shows the messages that
 * <i>would</i> be sent. The sounds shown are still mock data until the model exists (phase 3).
 */
public class MainWindow extends JFrame {

    private final FrontPanel frontPanel = new FrontPanel(this::onFrontPanel);
    private final NavigationBar navigationBar = new NavigationBar(this::showSection, this::onAction);
    private final PageBar pageBar = new PageBar(this::showPage, this::onWave);
    private final LibrarianPanel librarian = new LibrarianPanel(this::onLibrarianSelection, this::readBank,
            this::readAllBanks);
    private final InspectorPanel inspector = new InspectorPanel();
    private final MidiMonitorPanel monitor = new MidiMonitorPanel();
    private final KeyboardPanel keyboardPanel = new KeyboardPanel();
    private final StatusBar statusBar = new StatusBar();
    private final DeviceSession session = new DeviceSession();
    private final SoundLibrary library = new SoundLibrary();
    /** Copy of the device memory saved between sessions. */
    private final LibraryStore store = LibraryStore.defaultStore();
    /** Background reading of banks in progress, or null. */
    private LibrarySync sync;

    private final CardLayout editorCards = new CardLayout();
    private final JPanel editorArea = new JPanel(editorCards);
    private final Map<EditorSection, EditorView> editors = new EnumMap<>(EditorSection.class);
    private final Map<EditorSection, String> currentPage = new EnumMap<>(EditorSection.class);
    private final PatchEditorPanel patchEditor;
    private final PerformanceEditorPanel performanceEditor;
    private final EffectsEditorPanel effectsEditor = new EffectsEditorPanel();
    /** True while values read from the device are shown: knob changes must not be sent back. */
    private boolean loading;

    private EditorSection section = EditorSection.PATCH;
    private Knob lastKnob;
    private boolean modified;
    /** Last patch dump received with Get, sent back with Send. */
    private byte[] lastPatchDump;

    // Current items (mock), as "bank:number name"
    private String performanceBank = "RAM1";
    private int performanceNumber = 0;
    private String performanceName = "Ski Jam";
    private String patchBank = "RAM1";
    private int patchNumber = 2;
    private String patchName = "Glass Choir";
    private int currentPart = 1;

    public MainWindow() {
        super("Harmonia — KORG Wavestation SR");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        KnobFactory knobs = new KnobFactory(this::onKnobFocus, this::onKnobChange);
        patchEditor = new PatchEditorPanel(knobs, this::onEditorParameter);
        performanceEditor = new PerformanceEditorPanel(this::partPatchName, this::openPart);
        performanceEditor.setPartListener(new PerformanceEditorPanel.PartListener() {
            @Override
            public void partChanged(Part part, PartField field, int value) {
                onPartChanged(part, field, value);
            }

            @Override
            public void partSelected(Part part) {
                currentPart = part.getNumber();
                updateBreadcrumb();
            }

            @Override
            public void patchChanged(Part part, WavestationBank bank, int number) {
                onPartPatchChanged(part, bank, number);
            }
        });
        performanceEditor.setPatchNames(bank -> library.patchNames(bank).orElse(List.of()));
        effectsEditor.setListener(new EffectsEditorPanel.Listener() {
            @Override
            public void globalChanged(Parameter parameter, int value, String text) {
                effectsChanged("FX " + text);
                sendLive(parameter, 0, value);
            }

            @Override
            public void effectChanged(int fx, int type) {
                effectsChanged("FX" + fx + " " + PerformanceEffects.EFFECTS.get(type));
                sendLive(fx == 1 ? Parameter.FX1_PROG : Parameter.FX2_PROG, 0, type);
            }

            @Override
            public void effectParameterChanged(int fx, Parameter parameter, int value, String text) {
                effectsChanged("FX" + fx + " " + text);
                sendLive(parameter, fx, value);
            }
        });
        librarian.setNameSource(this::namesFromLibrary);
        library.addListener(bank -> SwingUtilities.invokeLater(() -> {
            librarian.refresh();
            performanceEditor.refresh();
        }));
        registerEditors();

        setContentPane(buildContent());
        loadStore();
        installShortcuts();
        wireKeyboard();

        monitor.setOnActivity(() -> frontPanel.getMidiLed().flash());
        monitor.log(Direction.INFO, "Sons affichés : données factices (phase 3)");
        session.addListener(new DeviceSession.Listener() {
            @Override
            public void connectionChanged(boolean connected, String description) {
                SwingUtilities.invokeLater(() -> onConnectionChanged(connected, description));
            }

            /*
             * Called on MIDI threads, possibly hundreds of times per second when playing fast:
             * the monitor batches the lines itself, and the Swing thread is only used for the
             * few messages that change the display (performance changes, keys).
             */
            @Override
            public void message(MidiConnection.Direction direction, byte[] message) {
                logMidi(direction, message);
                if (direction == MidiConnection.Direction.IN
                        && WavestationSysex.isType(message, MessageType.PERFORMANCE_DUMP)) {
                    performanceDumpReceived(message);
                } else if (direction == MidiConnection.Direction.IN && isPerformanceChange(message)) {
                    device().ifPresent(WavestationDevice::forgetEditContext);
                    SwingUtilities.invokeLater(() -> followDevice(message));
                } else if (direction == MidiConnection.Direction.IN && changesEditContext(message)) {
                    // part or wave chosen on the device front panel: select ours again before editing
                    device().ifPresent(WavestationDevice::forgetEditContext);
                }
            }

            @Override
            public void keyboard(byte[] message) {
                // Light the on-screen keys played on the master keyboard (notes only)
                if (PianoKeyboard.affectsKeys(message)) {
                    SwingUtilities.invokeLater(() -> {
                        keyboardPanel.getKeyboard().showMidi(message);
                        showNoteOnZones(message);
                    });
                }
            }
        });
        if (!session.connectWithSavedSettings()) {
            onConnectionChanged(false, null);
        }
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (sync != null) {
                    sync.cancel();
                }
                saveStore();
                saveLayout();
                session.close();
            }
        });

        showSection(EditorSection.PATCH);
        showPage("WAVES");
        SwingUtilities.invokeLater(() -> librarian.selectNumber(patchNumber));
        // fits small screens (laptop at 200 %: about 1440 x 860 usable); large screens get 1600 x 1000
        setMinimumSize(new Dimension(1024, 640));
        Rectangle screen = usableScreen();
        setSize(Math.min(1600, screen.width), Math.min(1000, screen.height));
        setLocationRelativeTo(null);
        if (screen.width < 1600 || screen.height < 1000) {
            setExtendedState(getExtendedState() | MAXIMIZED_BOTH);
        }
    }

    // ------------------------------------------------------------------ layout

    /** Layout choices remembered between sessions (panels shown, column widths). */
    private final Preferences layout = Preferences.userRoot().node("/com/harmonia/layout");
    private final JPanel keyboardWrapper = new JPanel(new BorderLayout());
    private final JPanel rightColumn = new JPanel(new BorderLayout(0, 10));
    private JToggleButton frontPanelToggle;
    private JToggleButton keyboardToggle;

    /**
     * The window: front panel, navigation and page bars on top; the librarian, the editor and the
     * inspector / MIDI monitor in three columns separated by dividers that can be dragged or folded
     * (arrows on the dividers); the keyboard and the status bar at the bottom. On small screens the
     * editor scrolls, and the front panel and the keyboard can be hidden from the status bar.
     */
    private JPanel buildContent() {
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(frontPanel);
        top.add(navigationBar);
        top.add(pageBar);

        librarian.setPreferredSize(new Dimension(layout.getInt("librarianWidth", 290), 400));
        librarian.setMinimumSize(new Dimension(240, 0));
        rightColumn.setOpaque(false);
        rightColumn.setPreferredSize(new Dimension(layout.getInt("inspectorWidth", 330), 400));
        rightColumn.setMinimumSize(new Dimension(220, 0));
        rightColumn.add(inspector, BorderLayout.NORTH);
        rightColumn.add(monitor, BorderLayout.CENTER);

        editorArea.setOpaque(false);
        editorArea.setMinimumSize(new Dimension(420, 0));
        JSplitPane editorAndRight = split(editorArea, rightColumn, 1.0);
        JSplitPane columns = split(librarian, editorAndRight, 0.0);
        // the columns start at their remembered widths, whatever the preferred width of the editor
        columns.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                columns.removeComponentListener(this);
                int lib = librarian.getPreferredSize().width;
                int right = rightColumn.getPreferredSize().width;
                // narrow window: the side columns give way first, so that the editor keeps 600 pixels
                int missing = 600 - (columns.getWidth() - lib - right - 2 * columns.getDividerSize());
                if (missing > 0) {
                    int r = Math.min(missing, Math.max(0, right - 220));
                    right -= r;
                    lib -= Math.min(missing - r, Math.max(0, lib - 240));
                }
                int rightWidth = right;
                columns.setDividerLocation(lib);
                SwingUtilities.invokeLater(() -> editorAndRight.setDividerLocation(editorAndRight.getWidth()
                        - editorAndRight.getDividerSize() - rightWidth));
            }
        });
        JPanel center = new JPanel(new BorderLayout());
        center.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        center.add(columns, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        keyboardWrapper.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
        keyboardPanel.setPreferredSize(new Dimension(100, 96));
        keyboardWrapper.add(keyboardPanel);
        bottom.add(keyboardWrapper, BorderLayout.CENTER);
        bottom.add(statusBar, BorderLayout.SOUTH);

        boolean small = usableScreen().height < 950;
        frontPanelToggle = statusBar.addViewToggle("Façade", "Afficher ou masquer la façade du SR (Ctrl+Maj+F)",
                layout.getBoolean("frontPanel", true), show -> showPanel(frontPanel, "frontPanel", show));
        keyboardToggle = statusBar.addViewToggle("Clavier", "Afficher ou masquer le clavier (Ctrl+Maj+K)",
                layout.getBoolean("keyboard", !small), show -> showPanel(keyboardWrapper, "keyboard", show));
        frontPanel.setVisible(frontPanelToggle.isSelected());
        keyboardWrapper.setVisible(keyboardToggle.isSelected());

        JPanel root = new JPanel(new BorderLayout());
        root.add(top, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    /** A divider between two columns; the side with the weight takes the extra width. */
    private static JSplitPane split(JComponent left, JComponent right, double weight) {
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, true, left, right);
        split.setResizeWeight(weight);
        split.setOneTouchExpandable(true);
        split.setDividerSize(10);
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        split.setContinuousLayout(true);
        return split;
    }

    private void showPanel(JComponent panel, String key, boolean show) {
        panel.setVisible(show);
        layout.putBoolean(key, show);
        getContentPane().revalidate();
        getContentPane().repaint();
    }

    /** Remembers the column widths for the next session. */
    private void saveLayout() {
        layout.putInt("librarianWidth", Math.max(240, librarian.getWidth()));
        layout.putInt("inspectorWidth", Math.max(220, rightColumn.getWidth()));
    }

    /** Screen area available for windows (without the task bar), or a large default without a screen. */
    private static Rectangle usableScreen() {
        try {
            return GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        } catch (HeadlessException e) {
            return new Rectangle(0, 0, 1920, 1080);
        }
    }

    private void registerEditors() {
        editors.put(EditorSection.LIBRARIAN, new PlaceholderEditor(EditorSection.LIBRARIAN,
                "Vue complète des banques : lecture et envoi des banques entières, comparaison, copie entre banques, "
                        + "bibliothèque locale de fichiers .syx et sauvegarde complète de l'appareil.",
                "phase 4"));
        editors.put(EditorSection.PERFORMANCE, performanceEditor);
        editors.put(EditorSection.PATCH, patchEditor);
        editors.put(EditorSection.WAVE_SEQ, new PlaceholderEditor(EditorSection.WAVE_SEQ,
                "Éditeur timeline des wave sequences : un bloc par pas (durée, crossfade, niveau), boucle visuelle, "
                        + "compteur des 500 pas de la banque.",
                "phase 8"));
        editors.put(EditorSection.EFFECTS, effectsEditor);
        editors.put(EditorSection.MULTISET, new PlaceholderEditor(EditorSection.MULTISET,
                "Les 32 multisets : 16 canaux MIDI avec performance, niveau et pan, et les effets propres au multiset.",
                "phase 7"));
        editors.put(EditorSection.GLOBAL, new PlaceholderEditor(EditorSection.GLOBAL,
                "Réglages MIDI et globaux de l'appareil : canal de base, mode MIDI, filtres de réception, remap, "
                        + "pédales, gammes micro-tonales et Performance Map.",
                "phase 9"));
        editors.forEach((s, view) -> {
            editorArea.add(ScrollableArea.wrap(view.component()), s.name());
            currentPage.put(s, s.pages().isEmpty() ? null : s.pages().get(0));
        });
    }

    // ------------------------------------------------------------------ navigation

    /** Shows a section (tab), as the PERF, MULTI and MIDI/GLOBAL buttons do on the device. */
    public void showSection(EditorSection s) {
        section = s;
        editorCards.show(editorArea, s.name());
        navigationBar.select(s);
        pageBar.setSection(s, currentPage.get(s));
        frontPanel.setLed(FrontPanel.Button.PERF, s != EditorSection.MULTISET);
        frontPanel.setLed(FrontPanel.Button.MULTI, s == EditorSection.MULTISET);
        frontPanel.setLed(FrontPanel.Button.EDIT, nextLevel(s) != null);
        updateBreadcrumb();
        updateLcd(null);
    }

    /** Selects a Wavestation page of the current section (page chips, PAGE+ and PAGE-). */
    public void showPage(String page) {
        currentPage.put(section, page);
        pageBar.selectPage(page);
        editors.get(section).showPage(page);
        updateLcd(null);
    }

    private void stepPage(int delta) {
        List<String> pages = section.pages();
        if (pages.isEmpty()) {
            return;
        }
        int i = Math.max(0, pages.indexOf(currentPage.get(section)));
        showPage(pages.get(Math.floorMod(i + delta, pages.size())));
    }

    /** The level reached with EDIT from a section (the "stairways" of the device), or null. */
    private static EditorSection nextLevel(EditorSection s) {
        return switch (s) {
            case LIBRARIAN -> EditorSection.PERFORMANCE;
            case PERFORMANCE -> EditorSection.PATCH;
            case PATCH -> EditorSection.WAVE_SEQ;
            default -> null;
        };
    }

    private void onFrontPanel(FrontPanel.Button button) {
        switch (button) {
            case PERF -> showSection(EditorSection.PERFORMANCE);
            case MULTI -> showSection(EditorSection.MULTISET);
            case MIDI_GLOBAL -> showSection(EditorSection.GLOBAL);
            case EDIT -> {
                EditorSection next = nextLevel(section);
                if (next != null) {
                    showSection(next);
                }
            }
            case PAGE_NEXT -> stepPage(1);
            case PAGE_PREVIOUS -> stepPage(-1);
            case YES -> increment(1);
            case NO -> increment(-1);
            case BANK -> librarian.nextBank();
            case WRITE_COMPARE -> onAction(NavigationBar.Action.WRITE);
            case CURSOR_LEFT -> KeyboardFocusManager.getCurrentKeyboardFocusManager().focusPreviousComponent(lastKnob);
            case CURSOR_RIGHT -> KeyboardFocusManager.getCurrentKeyboardFocusManager().focusNextComponent(lastKnob);
            case CURSOR_UP -> pageBar.stepWave(-1);
            case CURSOR_DOWN -> pageBar.stepWave(1);
        }
    }

    /** +1/YES and -1/NO: change the selected parameter, or the selected sound in the librarian. */
    private void increment(int delta) {
        if (lastKnob != null && lastKnob.isShowing()) {
            lastKnob.setValue(lastKnob.getValue() + delta);
        } else {
            librarian.step(delta);
        }
    }

    private void onWave(String wave) {
        patchEditor.setSelectedWave(wave);
        updateBreadcrumb();
        updateLcd(null);
    }

    private void onLibrarianSelection(LibrarianPanel.Kind kind, LibrarianPanel.Entry entry) {
        switch (kind) {
            case PERF -> {
                performanceBank = entry.bank();
                performanceNumber = entry.number();
                performanceName = entry.name();
                loadPerformance();
            }
            case PATCH -> {
                patchBank = entry.bank();
                patchNumber = entry.number();
                patchName = entry.name();
                loadPatch();
            }
            case WAVESEQ -> {
                // wave sequence editor: phase 8
            }
        }
        modified = false;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, false);
        updateBreadcrumb();
        updateLcd(null);
    }

    // ------------------------------------------------------------------ sounds read from the device

    private Optional<List<String>> namesFromLibrary(String bankLabel, LibrarianPanel.Kind kind) {
        Optional<WavestationBank> bank = WavestationBank.fromLabel(bankLabel);
        if (bank.isEmpty()) {
            return Optional.empty();
        }
        return switch (kind) {
            case PERF -> library.performanceNames(bank.get());
            case PATCH -> library.patchNames(bank.get());
            case WAVESEQ -> library.waveSequenceNames(bank.get());
        };
    }

    // ------------------------------------------------------------------ copy of the device memory

    /**
     * Startup: the banks saved at the end of the previous session are loaded, so that every sound
     * is known at once, without asking the device.
     */
    private void loadStore() {
        int banks = store.load(library).size();
        if (banks > 0) {
            monitor.log(Direction.INFO, banks + " banques chargées depuis la copie locale du SR (" + store.folder() + ")");
        }
    }

    /** End of session: everything known is saved (banks read entirely are already saved). */
    private void saveStore() {
        for (WavestationBank bank : WavestationBank.values()) {
            try {
                store.save(library, bank);
            } catch (RuntimeException e) {
                // the bank will be read again from the device next time
            }
        }
    }

    /** "Relire": reads a bank again from the device, in the background. */
    private void readBank(String bankLabel) {
        startSync(List.of(WavestationBank.fromLabel(bankLabel).orElseThrow()), "Relecture de " + bankLabel);
    }

    /** "Tout relire": the device may have been changed without Harmonia; every bank is read again. */
    private void readAllBanks() {
        if (device().isEmpty()) {
            monitor.log(Direction.INFO, "Connectez le SR (bouton MIDI…) pour relire ses banques");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, "Relire toutes les banques du SR (environ "
                + LibrarySync.estimatedSeconds(LibrarySync.ORDER.size()) / 60 + " minutes, en arrière-plan) ?\n"
                + "Utile si le SR a été modifié sans Harmonia. Vous pouvez continuer à travailler pendant ce temps.",
                "Tout relire", JOptionPane.OK_CANCEL_OPTION);
        if (answer == JOptionPane.OK_OPTION) {
            store.invalidate();
            startSync(LibrarySync.ORDER, "Relecture de toutes les banques");
        }
    }

    /**
     * Reads the global settings of the SR and warns when MIDI › Param is disabled: the SR then
     * ignores every parameter change, so real-time editing silently does nothing. At connection
     * the banks not known yet are read afterwards.
     */
    private void checkSystemSetup(boolean thenSync) {
        if (device().isEmpty()) {
            return;
        }
        statusBar.startActivity("system", "Lecture des réglages du SR");
        device().get().requestSystemSetup().whenComplete((dump, error) -> SwingUtilities.invokeLater(() -> {
            statusBar.endActivity("system");
            if (error != null) {
                monitor.log(Direction.INFO, "Réglages système du SR non lus : la vérification de MIDI › Param est "
                        + "impossible");
            } else {
                try {
                    systemSetupRead(Dumps.decodeSystemSetup(dump));
                } catch (RuntimeException e) {
                    monitor.log(Direction.INFO, "Réglages système du SR illisibles : " + e.getMessage());
                }
            }
            if (thenSync) {
                syncMissingBanks();
            }
        }));
    }

    private void systemSetupRead(SystemSetup setup) {
        String param = SystemSetup.paramName(setup.getParamEnable());
        monitor.log(Direction.INFO, "Réglages du SR : canal de base " + (setup.getMidiBase() + 1) + ", MIDI Param "
                + param);
        if (setup.isParamReceived()) {
            statusBar.setWarning(null, null, null);
            return;
        }
        statusBar.setWarning("Param sur " + param + " : le SR ignore l'édition en temps réel",
                "Cliquez ici pour relire les réglages du SR et passer Param sur RECV&TRANS",
                () -> checkSystemSetup(false));
        offerParamActivation(setup);
    }

    /**
     * MIDI Param does not receive: proposes to switch it to RECV&TRANS. Harmonia sends the global
     * settings it has just read back to the SR, with only that byte changed, then reads them again
     * to check.
     */
    private void offerParamActivation(SystemSetup setup) {
        String param = SystemSetup.paramName(setup.getParamEnable());
        Object[] options = { "Passer sur RECV&TRANS", "Plus tard" };
        int answer = JOptionPane.showOptionDialog(this,
                "Sur le SR, MIDI › Param est sur " + param + " : il ignore les changements de paramètres reçus.\n\n"
                        + "Les sons se lisent et se sélectionnent normalement, mais les réglages faits dans Harmonia\n"
                        + "(boutons, zones, effets…) n'auront aucun effet sur le son.\n\n"
                        + "Harmonia peut passer Param sur RECV&TRANS (réception et émission) : il renvoie au SR\n"
                        + "ses réglages système, avec ce seul réglage modifié.\n"
                        + "Vous pouvez aussi le faire sur le SR : MIDI/GLOBAL › page MIDI › Param.",
                "MIDI Param", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (answer != 0 || device().isEmpty()) {
            return;
        }
        setup.setParamEnable(SystemSetup.PARAM_RECEIVE_AND_TRANSMIT);
        statusBar.startActivity("system", "Réglage de MIDI Param");
        device().get().sendDump(Dumps.encodeSystemSetup(setup, channel()))
                .whenComplete((ok, error) -> SwingUtilities.invokeLater(() -> {
                    statusBar.endActivity("system");
                    if (error != null) {
                        reportError("Réglage de MIDI Param", error);
                    } else {
                        monitor.log(Direction.INFO, "Réglages système envoyés au SR (Data Load Complete)");
                        checkSystemSetup(false);     // reads them again: the warning goes away if it worked
                    }
                }));
    }

    /** At connection: reads in the background the banks that are not known yet (first use). */
    private void syncMissingBanks() {
        List<WavestationBank> missing = LibrarySync.missing(library, store);
        if (!missing.isEmpty()) {
            startSync(missing, "Première lecture de la mémoire du SR : " + missing.size() + " banques, environ "
                    + Math.max(1, LibrarySync.estimatedSeconds(missing.size()) / 60) + " min");
        }
    }

    /** Reads banks in the background, with a discreet progress text in the status bar. */
    private void startSync(List<WavestationBank> banks, String title) {
        if (device().isEmpty()) {
            monitor.log(Direction.INFO, "Connectez le SR (bouton MIDI…) pour lire ses banques");
            return;
        }
        if (sync != null) {
            monitor.log(Direction.INFO, "Une lecture est déjà en cours");
            return;
        }
        monitor.log(Direction.INFO, title);
        librarian.setReadEnabled(false);
        LibrarySync job = new LibrarySync(device().get(), library, store);
        sync = job;
        statusBar.startActivity("sync", "Lecture du SR");
        job.run(banks, new LibrarySync.Listener() {
            @Override
            public void reading(WavestationBank bank, LibrarySync.Step step, int done, int total) {
                SwingUtilities.invokeLater(() -> statusBar.startActivity("sync", "Lecture du SR : " + bank.label()
                        + ", " + step.label() + " (" + (done + 1) + "/" + total + ")"));
            }

            @Override
            public void bankRead(WavestationBank bank) {
                SwingUtilities.invokeLater(() -> monitor.log(Direction.INFO, "Banque " + bank.label() + " lue et enregistrée"));
            }
        }).thenAccept(result -> SwingUtilities.invokeLater(() -> {
            sync = null;
            statusBar.endActivity("sync");
            librarian.setReadEnabled(true);
            StringBuilder sb = new StringBuilder(result.cancelled() ? "Lecture interrompue" : "Lecture terminée");
            sb.append(" : ").append(result.read().size()).append(" banque(s) lue(s)");
            if (!result.absent().isEmpty()) {
                sb.append(", pas de carte");
            }
            if (!result.failed().isEmpty()) {
                sb.append(", échec pour ").append(result.failed().stream().map(WavestationBank::label).toList());
            }
            monitor.log(Direction.INFO, sb.toString());
        }));
    }

    /**
     * The performance editor changes the performance it shows: it works on a copy, so that the
     * library stays what the device memory holds until the performance is written.
     */
    private static Performance editableCopy(Performance perf) {
        return new Performance(perf.toBytes());
    }

    /**
     * A single performance dump received from the device. Besides the answers to our requests,
     * the SR sends the performance it has just loaded when its performance is changed from the
     * front panel (test T09): it is the content of that memory location, so the copy is updated
     * for free, and the performance editor shows it if it is the one displayed. MIDI thread.
     */
    private void performanceDumpReceived(byte[] dump) {
        Optional<WavestationBank> bank = WavestationSysex.bank(dump);
        int number = WavestationSysex.number(dump);
        if (!WavestationSysex.isValidDump(dump) || bank.isEmpty() || number < 0
                || number >= WavestationBank.PERFORMANCES) {
            return;
        }
        Performance perf;
        try {
            perf = Dumps.decodePerformance(dump);
        } catch (RuntimeException e) {
            return;
        }
        library.putPerformance(bank.get(), number, perf);
        try {
            store.save(library, bank.get());
        } catch (RuntimeException e) {
            // saved again at the end of the session
        }
        SwingUtilities.invokeLater(() -> {
            if (bank.get().label().equals(performanceBank) && number == performanceNumber) {
                performanceName = perf.getName();
                showPerformance(itemId(performanceBank, performanceNumber), perf);
                updateBreadcrumb();
                updateLcd(null);
            }
        });
    }

    /** Last Bank Select (controller 32) received from the device, for {@link #followDevice}. */
    private int deviceMidiBank;
    /** True while a performance chosen on the device is shown: it must not be selected again. */
    private boolean followingDevice;

    /**
     * Follows the performance changes made on the device front panel: the SR sends Bank Select
     * then Program Change (Player's Guide, 4.8); Harmonia shows the same performance.
     */
    private void followDevice(byte[] m) {
        int ch = channel();
        if (m.length == 3 && (m[0] & 0xFF) == (0xB0 | ch) && m[1] == 0x20) {
            deviceMidiBank = m[2];
        } else if (m.length == 2 && (m[0] & 0xFF) == (0xC0 | ch)) {
            int program = m[1] & 0x7F;
            WavestationBank.fromMidi(deviceMidiBank, program).ifPresent(bank -> {
                followingDevice = true;
                try {
                    librarian.show(LibrarianPanel.Kind.PERF, bank.label(), program % WavestationBank.PERFORMANCES);
                } finally {
                    followingDevice = false;
                }
            });
        }
    }

    /**
     * Shows the selected performance (from the library, or read from the device) and makes the
     * device play it (Bank Select + Program Change).
     */
    private void loadPerformance() {
        WavestationBank bank = WavestationBank.fromLabel(performanceBank).orElseThrow();
        if (device().isPresent() && !followingDevice) {
            device().get().selectPerformance(bank, performanceNumber);
        }
        String reference = itemId(performanceBank, performanceNumber);
        Optional<Performance> known = library.performance(bank, performanceNumber);
        if (known.isPresent()) {
            showPerformance(reference, known.get());
        } else if (device().isPresent()) {
            String activity = "read:" + reference;
            statusBar.startActivity(activity, "Lecture de la performance " + reference);
            library.loadPerformance(device().get(), bank, performanceNumber)
                    .whenComplete((perf, error) -> SwingUtilities.invokeLater(() -> {
                        statusBar.endActivity(activity);
                        if (error != null) {
                            reportError("Lecture de la performance " + reference, error);
                        } else if (reference.equals(itemId(performanceBank, performanceNumber))) {
                            performanceName = perf.getName();
                            showPerformance(reference, perf);
                            updateBreadcrumb();
                            updateLcd(null);
                        }
                    }));
        } else {
            showPerformance(reference, null);
        }
    }

    /** Shows the selected patch in the patch editor: from the library, or read from the device. */
    private void loadPatch() {
        WavestationBank bank = WavestationBank.fromLabel(patchBank).orElseThrow();
        String reference = itemId(patchBank, patchNumber);
        Optional<Patch> known = library.patch(bank, patchNumber);
        if (known.isPresent()) {
            displayPatch(known.get());
        } else if (device().isPresent()) {
            String activity = "read:" + reference;
            statusBar.startActivity(activity, "Lecture du patch " + reference);
            library.loadPatch(device().get(), bank, patchNumber)
                    .whenComplete((patch, error) -> SwingUtilities.invokeLater(() -> {
                        statusBar.endActivity(activity);
                        if (error != null) {
                            reportError("Lecture du patch " + reference, error);
                        } else if (reference.equals(itemId(patchBank, patchNumber))) {
                            displayPatch(patch);
                        }
                    }));
        }
    }

    private void displayPatch(Patch patch) {
        loading = true;
        try {
            patchEditor.showPatch(new Patch(patch.toBytes()));   // edited copy: the library mirrors the SR
        } finally {
            loading = false;
        }
        patchName = patch.getName();
        modified = false;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, false);
        if (lastKnob != null) {
            inspector.show(lastKnob);
        }
        updateBreadcrumb();
        updateLcd(null);
    }

    private String partPatchName(Part part) {
        return part.isUsed() ? library.patch(part.getBank(), part.getPatchNumber()).map(Patch::getName).orElse(null)
                : null;
    }

    /** Double-click on a part: open its patch, like EDIT on the EDIT PERF page. */
    private void openPart(Part part) {
        patchBank = part.getBank().label();
        patchNumber = part.getPatchNumber();
        String name = partPatchName(part);
        patchName = name != null ? name : "?";
        currentPart = part.getNumber();
        showSection(EditorSection.PATCH);
        loadPatch();
    }

    private void onAction(NavigationBar.Action action) {
        switch (action) {
            case CONNECT -> new ConnectionDialog(this, session).setVisible(true);
            case GET -> getPatch();
            case SEND -> sendPatch();
            case COMPARE -> monitor.log(Direction.INFO, "Compare : bascule version éditée / original (phase 6)");
            case WRITE -> write();
        }
    }

    // ------------------------------------------------------------------ device

    private void onConnectionChanged(boolean connected, String description) {
        statusBar.setConnection(connected, connected ? description
                : "Mode démonstration · aucun appareil connecté (bouton MIDI pour se connecter)");
        monitor.log(Direction.INFO, connected ? "Connecté" : "Non connecté : messages OUT simulés");
        keyboardPanel.getKeyboard().releaseAll();
        if (connected) {
            checkSystemSetup(true);
        } else if (sync != null) {
            sync.cancel();
        }
    }

    private Optional<WavestationDevice> device() {
        return session.device();
    }

    private WavestationBank patchBank() {
        return WavestationBank.fromLabel(patchBank).orElse(WavestationBank.RAM1);
    }

    /** Get: reads the current patch from the device again (shown in the editor, dump kept for Send). */
    private void getPatch() {
        WavestationBank bank = patchBank();
        if (device().isEmpty()) {
            simulated(WavestationSysex.patchRequest(channel(), bank, patchNumber));
            return;
        }
        device().get().requestPatch(bank, patchNumber).whenComplete((dump, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                reportError("Get", error);
            } else {
                lastPatchDump = dump;
                monitor.log(Direction.INFO, "Reçu : " + WavestationSysex.describe(dump));
                Patch patch = Dumps.decodePatch(dump);
                library.putPatch(bank, patchNumber, patch);
                displayPatch(patch);
            }
        }));
    }

    /** Send: sends the last received patch back to the device edit buffer. */
    private void sendPatch() {
        if (lastPatchDump == null) {
            monitor.log(Direction.INFO, "Rien à envoyer : faites d'abord Get");
            return;
        }
        if (device().isEmpty()) {
            simulated(lastPatchDump);
            return;
        }
        device().get().sendDump(lastPatchDump).whenComplete((ok, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                reportError("Send", error);
            } else {
                monitor.log(Direction.INFO, "Patch chargé dans le tampon d'édition (Data Load Complete)");
            }
        }));
    }

    /** Write (button, WRITE/CMP, Ctrl+Shift+W): the patch on the Patch page, the performance elsewhere. */
    private void write() {
        if (section == EditorSection.WAVE_SEQ) {
            monitor.log(Direction.INFO, "Write : l'éditeur de wave sequences arrive avec la phase 8");
            return;
        }
        writeSound(section == EditorSection.PATCH);
    }

    /**
     * Writes the patch or the performance shown, as edited, into the memory of the SR, at its
     * location or another one chosen by the user. The SR only stores whole banks: the bank is read
     * again, the sound put in its slot, the bank sent back, and the slot read to check.
     */
    private void writeSound(boolean isPatch) {
        Patch patch = isPatch ? patchEditor.getPatch() : null;
        Performance perf = isPatch ? null : performanceEditor.getPerformance();
        if (isPatch ? patch == null : perf == null) {
            monitor.log(Direction.INFO, "Write : choisissez d'abord " + (isPatch ? "un patch" : "une performance"));
            return;
        }
        String what = isPatch ? "le patch" : "la performance";
        String name = (isPatch ? patch.getName() : perf.getName()).trim();
        int count = isPatch ? WavestationBank.PATCHES : WavestationBank.PERFORMANCES;
        WavestationBank current = WavestationBank.fromLabel(isPatch ? patchBank : performanceBank)
                .orElse(WavestationBank.RAM1);
        int currentNumber = isPatch ? patchNumber : performanceNumber;
        JComboBox<WavestationBank> bankChoice = new JComboBox<>(java.util.Arrays.stream(WavestationBank.values())
                .filter(WavestationBank::isWritable).toArray(WavestationBank[]::new));
        bankChoice.setSelectedItem(current.isWritable() ? current : WavestationBank.RAM1);
        JSpinner numberChoice = new JSpinner(new SpinnerNumberModel(Math.min(currentNumber, count - 1), 0, count - 1, 1));
        JLabel replaced = new JLabel();
        Runnable updateReplaced = () -> {
            WavestationBank b = (WavestationBank) bankChoice.getSelectedItem();
            int n = (Integer) numberChoice.getValue();
            Optional<String> old = isPatch ? library.patch(b, n).map(Patch::getName)
                    : library.performance(b, n).map(Performance::getName);
            replaced.setText("Remplace : " + old.map(o -> "« " + o.trim() + " »").orElse("(emplacement non lu)"));
        };
        bankChoice.addActionListener(e -> updateReplaced.run());
        numberChoice.addChangeListener(e -> updateReplaced.run());
        updateReplaced.run();
        JPanel where = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
        where.add(new JLabel("Emplacement :"));
        where.add(bankChoice);
        where.add(numberChoice);
        Object[] message = { "Écrire " + what + " « " + name + " » dans la mémoire du SR"
                + (isPatch ? "." : " (parts et effets)."), " ", where, replaced, " ",
                "Le SR n'enregistre que des banques entières : Harmonia relit la banque, y place " + what + ",",
                "la renvoie puis vérifie (" + (isPatch ? "environ 30" : "environ 20") + " secondes). Memory Protect doit être sur OFF." };
        if (JOptionPane.showConfirmDialog(this, message, "Write", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        WavestationBank bank = (WavestationBank) bankChoice.getSelectedItem();
        int number = (Integer) numberChoice.getValue();
        if (device().isEmpty()) {
            monitor.log(Direction.INFO, "Write simulé : " + name + " → " + itemId(bank.label(), number)
                    + " (lecture de la banque, envoi de la banque, relecture)");
            return;
        }
        Patch patchCopy = isPatch ? new Patch(patch.toBytes()) : null;
        Performance perfCopy = isPatch ? null : new Performance(perf.toBytes());
        runWrite(isPatch, bank, number, name, () -> isPatch
                ? library.writePatch(device().get(), bank, number, patchCopy)
                : library.writePerformance(device().get(), bank, number, perfCopy));
    }

    /** Runs a write through the bank, with its progress, result and the Memory Protect case. */
    private void runWrite(boolean isPatch, WavestationBank bank, int number, String name,
            java.util.function.Supplier<java.util.concurrent.CompletableFuture<Boolean>> write) {
        String target = itemId(bank.label(), number);
        String activity = "write:" + target;
        statusBar.startActivity(activity, "Écriture de " + target);
        write.get().whenComplete((verified, error) -> SwingUtilities.invokeLater(() -> {
            statusBar.endActivity(activity);
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause()
                        : error;
                reportError("Write de " + target, error);
                if (cause instanceof BankNotStoredException) {
                    offerMemoryProtectOff(bank, () -> runWrite(isPatch, bank, number, name, write));
                } else {
                    JOptionPane.showMessageDialog(this, "L'écriture de " + target + " a échoué : voir le moniteur MIDI.",
                            "Write", JOptionPane.ERROR_MESSAGE);
                }
                return;
            }
            try {
                store.save(library, bank);
            } catch (RuntimeException e) {
                // saved again at the end of the session
            }
            if (verified) {
                monitor.log(Direction.INFO, "Écrit et vérifié : " + target + " « " + name + " »");
                modified = false;
                frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, false);
                updateStatus();
            } else {
                monitor.log(Direction.INFO, "Write de " + target + " : le son relu diffère de celui envoyé");
                JOptionPane.showMessageDialog(this, "La banque a été envoyée, mais le son relu en " + target
                        + " diffère de celui écrit.", "Write", JOptionPane.WARNING_MESSAGE);
            }
        }));
    }

    /**
     * The SR did not store the bank: Memory Protect is most likely on (the SR shows "Writ Prot Err"
     * and sends nothing back). Explains it, and offers to switch it off (MEM_PROTECT_INTERNAL or
     * MEM_PROTECT_CARD set to 0) and to try again.
     */
    private void offerMemoryProtectOff(WavestationBank bank, Runnable retry) {
        boolean card = bank == WavestationBank.CARD;
        Object[] options = { "Désactiver Memory Protect et réessayer", "Annuler" };
        int answer = JOptionPane.showOptionDialog(this,
                "Le SR n'a pas enregistré la banque " + bank.label() + ".\n\n"
                        + "Si son écran affiche « Writ Prot Err », la protection de la mémoire"
                        + (card ? " de la carte" : " interne") + " est active :\n"
                        + "MIDI/GLOBAL › page GLOBAL › Memory Protect" + (card ? " (Card)" : " (Internal)")
                        + " doit être sur OFF.\n\n"
                        + "Harmonia peut la désactiver (paramètre MEM_PROTECT_" + (card ? "CARD" : "INTERNAL")
                        + ") et réessayer.\nVous pourrez la réactiver ensuite sur le SR.",
                "Memory Protect", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (answer != 0 || device().isEmpty()) {
            return;
        }
        device().get().setParameter(card ? Parameter.MEM_PROTECT_CARD : Parameter.MEM_PROTECT_INTERNAL, 0);
        monitor.log(Direction.INFO, "Memory Protect" + (card ? " (carte)" : "") + " désactivé, nouvel essai d'écriture");
        retry.run();
    }

    private void reportError(String action, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        String text = cause instanceof java.util.concurrent.TimeoutException ? "pas de réponse de l'appareil"
                : cause.getMessage();
        monitor.log(Direction.INFO, action + " : échec, " + text);
    }

    private int channel() {
        return session.getSettings().channel();
    }

    /**
     * Sends a parameter change, or shows it as simulated when no device is connected. Patch
     * parameters apply to the current part (the one whose patch is open): the device selects it
     * first (CURRENT_PART).
     */
    private void sendParameter(MockParameter p, String value) {
        if (!navigationBar.isLiveEdit()) {
            return;
        }
        Parameter parameter = Parameter.of(p.number());
        if (device().isPresent()) {
            // logged by the session listener
            if (parameter.scope() == Parameter.Scope.PART) {
                device().get().setPartParameter(currentPart, parameter, value);
            } else {
                device().get().setParameter(p.number(), value);
            }
        } else {
            byte[] m = WavestationSysex.parameterChange(channel(), p.number(), value);
            monitor.logCoalesced("param:" + p.number(), Direction.OUT,
                    MidiBytes.toHex(m) + "  " + p.officialName() + scopeText(parameter) + " (simulé)");
            frontPanel.getMidiLed().flash();
        }
    }

    private String scopeText(Parameter parameter) {
        return parameter.scope() == Parameter.Scope.PART ? " · part " + currentPart : "";
    }

    /** A part setting changed in the performance editor: sent to the device in real time. */
    private void onPartChanged(Part part, PartField field, int value) {
        currentPart = part.getNumber();
        modified = true;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, true);
        updateStatus();
        frontPanel.getLcd().setLine2(("P" + part.getNumber() + " " + field.label() + ":" + field.format(value)));
        sendPartParameter(part.getNumber(), field.parameter(), value);
    }

    /**
     * Another patch chosen for a part: PART_PATCH_BANK (SysEx bank number) then PART_PATCH_NUM,
     * as Edisyn does.
     */
    private void onPartPatchChanged(Part part, WavestationBank bank, int number) {
        currentPart = part.getNumber();
        modified = true;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, true);
        updateStatus();
        String name = partPatchName(part);
        frontPanel.getLcd().setLine2("P" + part.getNumber() + " " + part.patchReference() + (name != null ? " " + name : ""));
        sendPartParameter(part.getNumber(), Parameter.PART_PATCH_BANK, bank.sysexNumber());
        sendPartParameter(part.getNumber(), Parameter.PART_PATCH_NUM, number);
    }

    /**
     * Shows a performance in the performance and effects editors. They both edit the same copy,
     * so that the library stays what the device memory holds until the performance is written.
     */
    private void showPerformance(String reference, Performance perf) {
        Performance copy = perf == null ? null : editableCopy(perf);
        performanceEditor.showPerformance(reference, copy);
        effectsEditor.showPerformance(reference, copy);
    }

    /** An effects setting changed: edited state, LCD, effects line of the performance editor. */
    private void effectsChanged(String lcdText) {
        modified = true;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, true);
        updateStatus();
        frontPanel.getLcd().setLine2(lcdText);
        performanceEditor.refreshEffects();
    }

    /**
     * Sends a global or effect parameter in real time (an effect parameter after CURRENT_FX), or
     * shows it as simulated without a device.
     *
     * @param fx effect 1 or 2 for an effect parameter, 0 otherwise
     */
    private void sendLive(Parameter parameter, int fx, int value) {
        if (!navigationBar.isLiveEdit()) {
            return;
        }
        if (device().isPresent()) {
            if (fx > 0) {
                device().get().setEffectParameter(fx, parameter, value);
            } else {
                device().get().setParameter(parameter, value);
            }
        } else {
            byte[] m = WavestationSysex.parameterChange(channel(), parameter.number(), WavestationSysex.signed(value));
            monitor.logCoalesced("param:" + parameter.number() + "@fx" + fx, Direction.OUT,
                    MidiBytes.toHex(m) + "  " + parameter.officialName() + (fx > 0 ? " · FX" + fx : "") + " (simulé)");
            frontPanel.getMidiLed().flash();
        }
    }

    /** Sends a part parameter (after CURRENT_PART), or shows it as simulated without a device. */
    private void sendPartParameter(int part, Parameter parameter, int value) {
        if (!navigationBar.isLiveEdit()) {
            return;
        }
        if (device().isPresent()) {
            device().get().setPartParameter(part, parameter, value);
        } else {
            byte[] m = WavestationSysex.parameterChange(channel(), parameter.number(), WavestationSysex.signed(value));
            monitor.logCoalesced("param:" + parameter.number() + "@" + part, Direction.OUT,
                    MidiBytes.toHex(m) + "  " + parameter.officialName() + " · part " + part + " (simulé)");
            frontPanel.getMidiLed().flash();
        }
    }

    /** Notes of the master keyboard on the zone map of the performance editor. */
    private void showNoteOnZones(byte[] m) {
        int type = m[0] & 0xF0;
        if (type == 0x90 || type == 0x80) {
            performanceEditor.showNote(m[1] & 0x7F, type == 0x90 && m[2] != 0);
        } else if (type == 0xB0) {
            for (int n = 0; n < 128; n++) {
                performanceEditor.showNote(n, false);
            }
        }
    }

    /** Parameter change received for CURRENT_PART or CURRENT_WAVE (front panel of the device). */
    private static boolean changesEditContext(byte[] m) {
        if (m.length < 8 || (m[0] & 0xFF) != 0xF0 || m[1] != 0x42 || m[3] != 0x28 || m[4] != 0x41) {
            return false;
        }
        int number = m[5] | m[6] << 7;
        return number == Parameter.CURRENT_PART.number() || number == Parameter.CURRENT_WAVE.number();
    }

    private void simulated(byte[] message) {
        monitor.log(Direction.OUT, MidiBytes.toHex(message, 12) + "  " + WavestationSysex.describe(message)
                + " (simulé)");
        frontPanel.getMidiLed().flash();
    }

    /** Bank Select LSB or Program Change: what the device sends when its performance changes. */
    private static boolean isPerformanceChange(byte[] m) {
        return (m.length == 2 && (m[0] & 0xF0) == 0xC0) || (m.length == 3 && (m[0] & 0xF0) == 0xB0 && m[1] == 0x20);
    }

    /**
     * Shows a message of the real MIDI traffic in the monitor. Any thread. Streams of the same
     * kind (a parameter being turned, aftertouch, pitch bend, a controller) update a single line.
     */
    private void logMidi(MidiConnection.Direction direction, byte[] message) {
        Direction d = direction == MidiConnection.Direction.IN ? Direction.IN : Direction.OUT;
        String text = MidiBytes.toHex(message, 12);
        String detail = "";
        String key = null;
        int status = message[0] & 0xFF;
        int type = status & 0xF0;
        Optional<MessageType> sysex = WavestationSysex.type(message);
        if (sysex.isPresent()) {
            detail = WavestationSysex.describe(message);
            MessageType t = sysex.get();
            if (t == MessageType.PARAMETER_CHANGE || t == MessageType.PARAMETER_CHANGE_EXPANDED
                    || t == MessageType.PARAMETER_CHANGE_SR) {
                key = d + ":param:" + ((message[5] & 0x7F) | ((message[6] & 0x7F) << 7));
            }
        } else if (message.length == 2 && type == 0xC0) {
            detail = "Program change " + (message[1] & 0x7F);
        } else if (message.length == 3 && type == 0xB0 && (message[1] == 0x00 || message[1] == 0x20)) {
            detail = "Bank select " + (message[1] == 0 ? "MSB " : "LSB ") + message[2];
        } else if (message.length == 3 && (type == 0x80 || type == 0x90)) {
            boolean on = type == 0x90 && message[2] != 0;
            detail = "Note " + (on ? "on " : "off ") + PianoKeyboard.noteName(message[1] & 0x7F);
        } else if (message.length == 3 && type == 0xB0) {
            detail = "Contrôleur " + message[1] + " = " + message[2];
            key = d + ":cc:" + status + ":" + message[1];
        } else if (type == 0xD0 || type == 0xA0) {
            detail = "Aftertouch";
            key = d + ":at:" + status;
        } else if (type == 0xE0) {
            detail = "Pitch bend";
            key = d + ":pb:" + status;
        }
        monitor.post(d, text, detail, key);
    }

    // ------------------------------------------------------------------ knobs

    private void onKnobFocus(Knob knob) {
        lastKnob = knob;
        inspector.show(knob);
        MockParameter p = (MockParameter) knob.getClientProperty(MockParameter.class);
        if (p != null && section.pages().contains(p.page())) {
            showPage(p.page());
        }
        updateLcd(knob);
    }

    /** Changes made with the graphical editors (vector pad). */
    private void onEditorParameter(MockParameter p, String value, String lcdText) {
        if (loading) {
            return;
        }
        if (section == EditorSection.PATCH && !p.page().equals(currentPage.get(section))) {
            showPage(p.page());
        }
        frontPanel.getLcd().setLine2(lcdText);
        if (p != MockParameter.MIX_POINT) {
            modified = true;
            frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, true);
            updateStatus();
        }
        sendParameter(p, value);
    }

    private void onKnobChange(Knob knob) {
        if (loading) {
            return;
        }
        if (knob != lastKnob) {
            onKnobFocus(knob);
        }
        inspector.valueChanged(knob);
        updateLcd(knob);
        modified = true;
        frontPanel.setLed(FrontPanel.Button.WRITE_COMPARE, true);
        updateStatus();

        MockParameter p = (MockParameter) knob.getClientProperty(MockParameter.class);
        if (p != null) {
            sendParameter(p, knob.getValueText());
        }
    }

    // ------------------------------------------------------------------ display

    private void updateLcd(Knob knob) {
        String line1;
        String line2;
        switch (section) {
            case PATCH -> {
                String page = currentPage.get(section);
                line1 = String.format("%-11s%s W%s", page, shortId(patchBank, patchNumber), shortWave());
                line2 = knob != null ? knob.getLabel() + ":" + knob.getValueText() : patchName;
            }
            case PERFORMANCE -> {
                line1 = String.format("%-11s%s", currentPage.get(section), itemId(performanceBank, performanceNumber));
                line2 = performanceName;
            }
            case LIBRARIAN -> {
                line1 = "PERFORM    " + itemId(performanceBank, performanceNumber);
                line2 = performanceName;
            }
            default -> {
                String page = currentPage.get(section);
                line1 = page != null ? page : section.lcdName();
                line2 = "";
            }
        }
        frontPanel.getLcd().setLines(line1, line2);
    }

    private String shortWave() {
        String w = pageBar.getWave();
        return "All".equals(w) ? "*" : w;
    }

    private void updateBreadcrumb() {
        String perf = "PERF " + itemId(performanceBank, performanceNumber) + " " + performanceName;
        String patch = "PATCH " + itemId(patchBank, patchNumber) + " " + patchName;
        switch (section) {
            case PERFORMANCE -> pageBar.setBreadcrumb(perf);
            case PATCH -> pageBar.setBreadcrumb(perf, "Part " + currentPart, patch, "Wave " + pageBar.getWave());
            case WAVE_SEQ -> pageBar.setBreadcrumb(perf, "Part " + currentPart, patch, "Wave " + pageBar.getWave(), "WSEQ");
            default -> pageBar.setBreadcrumb(section.title());
        }
        updateStatus();
    }

    private void updateStatus() {
        statusBar.setRightText((navigationBar.isLiveEdit() ? "Live edit ON" : "Live edit OFF")
                + " · 40 ms/param · Patch " + itemId(patchBank, patchNumber)
                + (modified ? " modifié ●" : " à jour"));
    }

    private static String itemId(String bank, int number) {
        return bank + ":" + String.format("%02d", number);
    }

    /** Short form used on the device LCD: "1:12" for RAM1, "C:03" for the card. */
    private static String shortId(String bank, int number) {
        String b = WavestationBank.fromLabel(bank).map(WavestationBank::shortLabel).orElse(bank);
        return b + ":" + String.format("%02d", number);
    }


    // ------------------------------------------------------------------ keyboard

    /** On-screen keyboard: notes go to the device, or are shown as simulated. */
    private void wireKeyboard() {
        keyboardPanel.getKeyboard().addNoteListener(new PianoKeyboard.NoteListener() {
            @Override
            public void noteOn(int note, int velocity) {
                performanceEditor.showNote(note, true);   // lit on the zone map too
                play(new byte[] { (byte) (0x90 | channel()), (byte) note, (byte) velocity });
            }

            @Override
            public void noteOff(int note) {
                performanceEditor.showNote(note, false);
                play(new byte[] { (byte) (0x80 | channel()), (byte) note, 0 });
            }
        });
    }

    private void play(byte[] message) {
        Optional<MidiConnection> connection = session.connection();
        if (connection.isPresent()) {
            connection.get().getQueue().sendNow(message); // logged by the session listener
        } else {
            boolean on = (message[0] & 0xF0) == 0x90;
            monitor.log(Direction.OUT, MidiBytes.toHex(message) + "  Note " + (on ? "on " : "off ")
                    + PianoKeyboard.noteName(message[1]) + " (simulé)");
            frontPanel.getMidiLed().flash();
        }
    }

    /**
     * Keyboard shortcuts:
     * Ctrl+1..7 sections, Ctrl+PgDn / Ctrl+PgUp pages (PAGE+ / PAGE-), Ctrl+E EDIT,
     * Ctrl+B BANK, Ctrl+Shift+W WRITE.
     */
    private void installShortcuts() {
        JComponent root = getRootPane();
        EditorSection[] sections = EditorSection.values();
        for (int i = 0; i < sections.length; i++) {
            EditorSection s = sections[i];
            bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_1 + i, InputEvent.CTRL_DOWN_MASK), "section" + i,
                    () -> showSection(s));
        }
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, InputEvent.CTRL_DOWN_MASK), "pageNext",
                () -> onFrontPanel(FrontPanel.Button.PAGE_NEXT));
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, InputEvent.CTRL_DOWN_MASK), "pagePrevious",
                () -> onFrontPanel(FrontPanel.Button.PAGE_PREVIOUS));
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK), "edit",
                () -> onFrontPanel(FrontPanel.Button.EDIT));
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_B, InputEvent.CTRL_DOWN_MASK), "bank",
                () -> onFrontPanel(FrontPanel.Button.BANK));
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_W, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                "write", () -> onFrontPanel(FrontPanel.Button.WRITE_COMPARE));
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                "toggleFrontPanel", () -> frontPanelToggle.doClick());
        bind(root, KeyStroke.getKeyStroke(KeyEvent.VK_K, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                "toggleKeyboard", () -> keyboardToggle.doClick());
    }

    private static void bind(JComponent c, KeyStroke key, String name, Runnable action) {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
        c.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                action.run();
            }
        });
    }
}
