import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.time.LocalTime;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.prefs.BackingStoreException;

// Frontend for CampusFlow
public class CampusFlowUI extends JFrame {
    private static final Color BG = new Color(18, 23, 35), PANEL = new Color(27, 35, 51),
            FIELD = new Color(40, 50, 69), INK = new Color(241, 245, 252),
            MUTED = new Color(168, 181, 203), ACCENT = new Color(119, 232, 185),
            WARN = new Color(255, 190, 125);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US).withResolverStyle(java.time.format.ResolverStyle.STRICT);
    private final JTextField name = new JTextField();
    private final JComboBox<String> sleepStart = timePicker(23, 0), sleepEnd = timePicker(7, 0);
    // Use the school time zone even if the sandbox clock runs in UTC.
    private static final ZoneId SCHOOL_ZONE = ZoneId.of("America/New_York");
    private final JButton weekButton = button("", false);
    private final JPanel dayStrip = new JPanel(new GridLayout(1, 7, 4, 0));
    private final JPopupMenu picker = new JPopupMenu();
    private final JPanel monthGrid = new JPanel(new GridLayout(7, 7, 2, 2));
    private final JLabel monthTitle = label("", 15, INK, true);
    private final JButton previous = button("<", false);
    private YearMonth shownMonth;
    private final JPanel classList = stack(), calendar = stack();
    private final JTabbedPane tabs = new JTabbedPane();
    private final Map<LocalDate, DayData> days = new HashMap<>();
    private LocalDate weekStart, activeDate;
    private DayData activeDay;
    private boolean loadingDay;
    private final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US);
    private final JTextField custom = new JTextField();
    private final JSpinner customMinutes = minutes(30);
    private ArrayList<Task> tasks = new ArrayList<>();
    private final JPanel taskList = stack(), results = stack();
    private final JLabel count = label("0 tasks added", 13, MUTED, false);
    private final JLabel summary = label("Your day is waiting", 20, INK, true);
    private final JLabel status = label("Choose your tasks, then generate your plan.", 13, MUTED, false);
    private final JButton generate = button("Generate day schedule", true);
    // ADDED: Store the current plan and completed tasks.
    private List<CampusFlow.ScheduledTask> plan = new ArrayList<>();
    private boolean[] completed;
    private LocalTime bed, wake, lastStart;
    private String student;
    private String[] savedRoutine;
    private ArrayList<SchoolClass> savedClasses = new ArrayList<>();
    private final JButton recover = button("Recover my day", false);
    private final JLabel score = label("Schedule fit: --", 14, ACCENT, true);
    private final JLabel progress = label("", 13, MUTED, false);

    private static class Task {
        final String title;
        final JSpinner duration;
        CampusFlow.TaskTiming timing;
        String notes = "";
        Task(String title, int duration) { this.title = title; this.duration = minutes(duration); }
    }

    private static class SchoolClass {
        String title;
        LocalTime start, end;

        SchoolClass(String title, LocalTime start, LocalTime end) {
            this.title = title;
            this.start = start;
            this.end = end;
        }
    }

    // Each date has its own routine, tasks and generated schedule.
    private static class DayData {
        String bedtime = "11:00 PM", wakeTime = "7:00 AM";
        ArrayList<SchoolClass> classes = new ArrayList<>();
        ArrayList<Task> tasks = new ArrayList<>();
        List<CampusFlow.ScheduledTask> plan = new ArrayList<>();
        boolean[] completed;
        LocalTime bed, wake, lastStart;
        String student;
    }

    public CampusFlowUI() {
        super("CampusFlow | Weekly Planner");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        // Leave room for the sandbox window border.
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(560, screen.width), Math.min(710, screen.height));
        setLocation(screen.x, screen.y);
        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBackground(BG);
        root.setBorder(new EmptyBorder(10, 12, 10, 12));
        setContentPane(root);

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.add(label("CampusFlow", 21, INK, true), BorderLayout.WEST);
        header.add(weekButton, BorderLayout.EAST);
        top.add(header, BorderLayout.NORTH);
        dayStrip.setOpaque(false);
        top.add(dayStrip, BorderLayout.CENTER);
        root.add(top, BorderLayout.NORTH);
        buildPicker();

        JPanel left = stack();
        JPanel basics = section("01  Your day", "Choose your fixed commitments.");
        styleField(name); name.setToolTipText("Optional: enter your name");
        basics.add(label("Name (optional)", 12, MUTED, true)); basics.add(Box.createVerticalStrut(4));
        name.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34)); basics.add(name);
        basics.add(Box.createVerticalStrut(10));
        JPanel timeGrid = new JPanel(new GridLayout(1, 2, 10, 8)); timeGrid.setOpaque(false);
        timeGrid.add(labeled("Bedtime", sleepStart)); timeGrid.add(labeled("Wake up", sleepEnd));
        basics.add(timeGrid);
        basics.add(Box.createVerticalStrut(12));
        basics.add(label("Classes for this day", 14, INK, true));
        basics.add(Box.createVerticalStrut(6));
        basics.add(classList);
        JButton addClass = button("+ Add class", false);
        addClass.addActionListener(e -> editClass(-1));
        basics.add(Box.createVerticalStrut(8));
        basics.add(addClass);
        basics.add(Box.createVerticalStrut(8));
        JPanel routineButtons = new JPanel(new GridLayout(1, 2, 6, 0));
        routineButtons.setOpaque(false);
        JButton saveRoutine = button("Save routine", false);
        JButton loadRoutine = button("Use saved routine", false);
        saveRoutine.addActionListener(e -> saveRoutine());
        loadRoutine.addActionListener(e -> loadRoutine(true));
        routineButtons.add(saveRoutine);
        routineButtons.add(loadRoutine);
        routineButtons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        timeGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
        basics.add(routineButtons);
        left.add(basics);
        left.add(Box.createVerticalStrut(18));
        JButton continueButton = button("Continue to tasks  >", true);
        continueButton.addActionListener(e -> tabs.setSelectedIndex(1));
        left.add(continueButton);
        left.add(Box.createVerticalGlue());
        JPanel taskPanel = stack();

        JPanel quick = section("02  Quick add", "Tap a task. Adjust its duration below if needed.");
        JPanel presets = new JPanel(new GridLayout(0, 2, 7, 7)); presets.setOpaque(false);
        String[] titles = {"Homework", "Study", "Project", "Exam prep", "Work", "Break"};
        int[] durations = {45, 30, 60, 60, 120, 15};
        for (int i=0; i<titles.length; i++) {
            final String title = titles[i]; final int duration = durations[i];
            JButton b = button("+ " + title, false);
            b.setToolTipText("Add " + title + " (" + duration + " minutes)");
            b.addActionListener(e -> addTask(title, duration)); presets.add(b);
        }
        presets.setMaximumSize(new Dimension(Integer.MAX_VALUE, 116));
        quick.add(presets); quick.add(Box.createVerticalStrut(12));
        quick.add(label("Other / custom task", 12, MUTED, true)); quick.add(Box.createVerticalStrut(5));
        JPanel customRow = new JPanel(new BorderLayout(6, 0)); customRow.setOpaque(false);
        styleField(custom); custom.setToolTipText("Type a custom task name");
        customMinutes.setPreferredSize(new Dimension(68, 34)); customMinutes.setToolTipText("Duration in minutes");
        JButton add = button("Add", true);
        JPanel customRight = new JPanel(new BorderLayout(6,0)); customRight.setOpaque(false);
        customRight.add(customMinutes, BorderLayout.CENTER); customRight.add(add, BorderLayout.EAST);
        customRow.add(custom, BorderLayout.CENTER); customRow.add(customRight, BorderLayout.EAST);
        customRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        quick.add(customRow); add.addActionListener(e -> addCustom()); custom.addActionListener(e -> addCustom());
        JButton blockTime = button("Block unavailable time", false);
        blockTime.addActionListener(e -> {
            if (tasks.size() >= 100) { message("You can add up to 100 tasks."); return; }
            Task task = new Task("Unavailable", 30);
            if (editTiming(task, true)) {
                task.duration.addChangeListener(event -> { if (tasks.contains(task)) invalidatePlan(); });
                tasks.add(task);
                refreshTasks();
            }
        });
        quick.add(Box.createVerticalStrut(8));
        quick.add(blockTime);
        taskPanel.add(quick); taskPanel.add(Box.createVerticalStrut(12));

        JPanel queue = section("03  Your tasks", "Set a time only if a task has a restriction.");
        queue.add(count); queue.add(Box.createVerticalStrut(7)); queue.add(taskList);
        JButton clear = button("Clear all tasks", false); clear.setAlignmentX(Component.LEFT_ALIGNMENT);
        clear.addActionListener(e -> { tasks.clear(); refreshTasks(); });
        queue.add(Box.createVerticalStrut(8));
        JPanel taskButtons = new JPanel(new GridLayout(1, 2, 6, 0));
        taskButtons.setOpaque(false);
        JButton findTime = button("Free time finder", true);
        findTime.addActionListener(e -> findFreeTime());
        taskButtons.add(clear);
        taskButtons.add(findTime);
        taskButtons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        queue.add(taskButtons);
        taskPanel.add(queue); taskPanel.add(Box.createVerticalStrut(18)); taskPanel.add(Box.createVerticalGlue());

        JPanel right = section("Your schedule", "Check off tasks as you finish them.");
        right.add(summary);
        right.add(Box.createVerticalStrut(5));
        right.add(score);
        right.add(progress);
        right.add(Box.createVerticalStrut(9));
        recover.setEnabled(false);
        recover.addActionListener(e -> recoverDay());
        right.add(recover);
        right.add(Box.createVerticalStrut(10));
        right.add(results);
        right.add(Box.createVerticalGlue());
        emptyResults();
        // Editing the inputs invalidates the old plan.
        for (JComboBox<String> picker : java.util.Arrays.asList(sleepStart, sleepEnd)) {
            picker.addActionListener(e -> invalidatePlan());
            JTextField editor = (JTextField) picker.getEditor().getEditorComponent();
            editor.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
            });
        }
        name.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidatePlan(); }
        });

        tabs.addTab("Routine", scroll(left));
        tabs.addTab("Tasks", scroll(taskPanel));
        tabs.addTab("Schedule", scroll(right));

        JPanel weekly = new JPanel(new BorderLayout(0, 12));
        weekly.setOpaque(false);
        JButton generateWeek = button("Generate week", true);
        generateWeek.addActionListener(e -> generateWeek());
        weekly.add(generateWeek, BorderLayout.NORTH);
        calendar.setOpaque(false);
        JScrollPane weekScroll = scroll(calendar);
        weekScroll.getViewport().setBackground(BG);
        weekScroll.setBorder(null);
        weekly.add(weekScroll, BorderLayout.CENTER);
        tabs.addTab("Week", weekly);
        root.add(tabs, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(8, 6));
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(0, 0, 0, 0));
        footer.add(status, BorderLayout.NORTH);
        footer.add(generate, BorderLayout.SOUTH);
        root.add(footer, BorderLayout.SOUTH);
        alignStacks(left); alignStacks(taskPanel); alignStacks(right);
        generate.addActionListener(e -> {
            if (generateSchedule()) tabs.setSelectedIndex(2);
        });
        chooseWeek(LocalDate.now(SCHOOL_ZONE));
    }

    private DayData getDay(LocalDate date) {
        if (!days.containsKey(date)) days.put(date, new DayData());
        return days.get(date);
    }

    private void buildPicker() {
        JPanel box = new JPanel(new BorderLayout(0, 8));
        box.setBackground(PANEL);
        box.setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JButton next = button(">", false);
        previous.setToolTipText("Previous month");
        next.setToolTipText("Next month");
        previous.addActionListener(e -> showMonth(shownMonth.minusMonths(1)));
        next.addActionListener(e -> showMonth(shownMonth.plusMonths(1)));
        monthTitle.setHorizontalAlignment(SwingConstants.CENTER);
        header.add(previous, BorderLayout.WEST);
        header.add(monthTitle, BorderLayout.CENTER);
        header.add(next, BorderLayout.EAST);
        box.add(header, BorderLayout.NORTH);
        monthGrid.setBackground(PANEL);
        monthGrid.setPreferredSize(new Dimension(280, 210));
        box.add(monthGrid, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(6, 0));
        bottom.setOpaque(false);
        JButton today = button("Today", false);
        today.addActionListener(e -> chooseWeek(LocalDate.now(SCHOOL_ZONE)));
        bottom.add(label("Pick the first of 7 days", 12, MUTED, false), BorderLayout.CENTER);
        bottom.add(today, BorderLayout.EAST);
        box.add(bottom, BorderLayout.SOUTH);
        picker.setBorder(BorderFactory.createLineBorder(FIELD));
        picker.add(box);
        weekButton.setToolTipText("Choose a start date");
        weekButton.addActionListener(e -> {
            showMonth(YearMonth.from(weekStart));
            picker.show(weekButton, weekButton.getWidth() - picker.getPreferredSize().width,
                weekButton.getHeight() + 3);
        });
    }

    private void showMonth(YearMonth month) {
        LocalDate today = LocalDate.now(SCHOOL_ZONE);
        YearMonth current = YearMonth.from(today);
        shownMonth = month.isBefore(current) ? current : month;
        previous.setEnabled(shownMonth.isAfter(current));
        monthTitle.setText(shownMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)));
        monthGrid.removeAll();
        for (String name : new String[] {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"}) {
            JLabel heading = label(name, 12, MUTED, true);
            heading.setHorizontalAlignment(SwingConstants.CENTER);
            monthGrid.add(heading);
        }
        LocalDate first = shownMonth.atDay(1);
        LocalDate monday = first.minusDays(first.getDayOfWeek().getValue() - 1);
        for (int i = 0; i < 42; i++) {
            LocalDate date = monday.plusDays(i);
            boolean selected = !date.isBefore(weekStart) && date.isBefore(weekStart.plusDays(7));
            JButton cell = button(String.valueOf(date.getDayOfMonth()), selected);
            cell.setBorder(new EmptyBorder(1, 1, 1, 1));
            if (!selected) {
                cell.setBackground(PANEL);
                if (!YearMonth.from(date).equals(shownMonth)) cell.setForeground(MUTED);
            }
            if (date.equals(today)) cell.setBorder(BorderFactory.createLineBorder(ACCENT));
            if (date.isBefore(today)) {
                cell.setEnabled(false);
                cell.setBackground(PANEL);
            } else {
                cell.setToolTipText(date.format(DATE) + " through " + date.plusDays(6).format(DATE));
                cell.addActionListener(e -> chooseWeek(date));
            }
            monthGrid.add(cell);
        }
        monthGrid.revalidate();
        monthGrid.repaint();
    }

    // Only the first date is chosen. The other six always follow it.
    private void chooseWeek(LocalDate first) {
        picker.setVisible(false);
        LocalDate today = LocalDate.now(SCHOOL_ZONE);
        if (first.isBefore(today)) return;
        weekStart = first;
        LocalDate last = first.plusDays(6);
        DateTimeFormatter shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.US);
        String startLabel = first.format(shortDate);
        if (first.getYear() != last.getYear()) startLabel += ", " + first.getYear();
        weekButton.setText(startLabel + " - " + last.format(shortDate) + ", " + last.getYear() + "  ▼");
        switchDay(first);
    }

    private void refreshDayStrip() {
        dayStrip.removeAll();
        DateTimeFormatter weekday = DateTimeFormatter.ofPattern("EEE", Locale.US);
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            String text = "<html><center>" + date.format(weekday) + "<br>"
                + date.getDayOfMonth() + "</center></html>";
            JButton b = button(text, date.equals(activeDate));
            b.setBorder(new EmptyBorder(4, 1, 4, 1));
            b.setToolTipText(date.format(DATE));
            b.addActionListener(e -> switchDay(date));
            dayStrip.add(b);
        }
        dayStrip.revalidate();
        dayStrip.repaint();
    }

    private void saveActiveDay() {
        if (activeDay == null || loadingDay) return;
        activeDay.bedtime = sleepStart.getEditor().getItem().toString();
        activeDay.wakeTime = sleepEnd.getEditor().getItem().toString();
        activeDay.plan = plan;
        activeDay.completed = completed;
        activeDay.bed = bed;
        activeDay.wake = wake;
        activeDay.lastStart = lastStart;
        activeDay.student = student;
    }

    private void switchDay(LocalDate date) {
        LocalDate today = LocalDate.now(SCHOOL_ZONE);
        if (date.isBefore(today)) {
            chooseWeek(today);
            return;
        }
        saveActiveDay();
        activeDate = date;
        refreshDayStrip();
        activeDay = getDay(date);
        loadingDay = true;
        restoreDay();
        loadingDay = false;
        updateWeekCalendar();
    }

    private void restoreDay() {
        sleepStart.setSelectedItem(activeDay.bedtime);
        sleepEnd.setSelectedItem(activeDay.wakeTime);
        tasks = activeDay.tasks;
        plan = activeDay.plan;
        completed = activeDay.completed;
        bed = activeDay.bed;
        wake = activeDay.wake;
        lastStart = activeDay.lastStart;
        student = activeDay.student;
        refreshClasses();
        refreshTasks(false);
        if (completed != null) {
            recover.setEnabled(true);
            showSchedule();
        } else {
            resetResults();
        }
        status.setText("Planning " + activeDate.format(DATE));
    }

    private List<CampusFlow.TimeBlock> classBlocks(DayData data) {
        List<CampusFlow.TimeBlock> blocks = new ArrayList<>();
        for (SchoolClass c : data.classes) blocks.add(new CampusFlow.TimeBlock(c.start, c.end));
        return blocks;
    }

    private void editClass(int index) {
        SchoolClass old = index < 0 ? null : activeDay.classes.get(index);
        JTextField title = new JTextField(old == null ? "" : old.title);
        JComboBox<String> from = timePicker(9, 0), until = timePicker(10, 0);
        if (old != null) {
            from.setSelectedItem(old.start.format(TIME));
            until.setSelectedItem(old.end.format(TIME));
        }
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 5));
        form.add(new JLabel("Class name")); form.add(title);
        form.add(new JLabel("Start")); form.add(from);
        form.add(new JLabel("End")); form.add(until);
        while (JOptionPane.showConfirmDialog(this, form, "Class times",
            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            try {
                LocalTime a = readTime(from), b = readTime(until);
                if (title.getText().trim().isEmpty() || a.equals(b)) {
                    message("Enter a class name and different start/end times.");
                    continue;
                }
                SchoolClass c = new SchoolClass(title.getText().trim(), a, b);
                if (index < 0) activeDay.classes.add(c);
                else activeDay.classes.set(index, c);
                invalidatePlan();
                refreshClasses();
                return;
            } catch (RuntimeException e) { message("Enter valid times, such as 8:07 AM."); }
        }
    }

    private void refreshClasses() {
        classList.removeAll();
        if (activeDay.classes.isEmpty()) classList.add(label("No classes added.", 12, MUTED, false));
        for (int i = 0; i < activeDay.classes.size(); i++) {
            SchoolClass c = activeDay.classes.get(i);
            final int index = i;
            JPanel row = resultCard("CLASS", c.title, c.start.format(TIME) + " - " + c.end.format(TIME), MUTED);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
            actions.setOpaque(false);
            JButton edit = button("Edit", false), remove = button("Remove", false);
            edit.addActionListener(e -> editClass(index));
            remove.addActionListener(e -> { activeDay.classes.remove(index); invalidatePlan(); refreshClasses(); });
            actions.add(edit); actions.add(remove);
            row.add(actions, BorderLayout.EAST);
            classList.add(row); classList.add(Box.createVerticalStrut(5));
        }
        classList.revalidate();
        classList.repaint();
    }

    private void updateWeekCalendar() {
        if (weekStart == null || loadingDay) return;
        calendar.removeAll();
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            DayData data = getDay(date);
            JPanel column = new JPanel(new BorderLayout(0, 6));
            column.setBackground(PANEL);
            column.setBorder(new EmptyBorder(6, 5, 6, 5));
            column.setAlignmentX(Component.LEFT_ALIGNMENT);
            JButton heading = button(date.format(DATE), date.equals(activeDate));
            heading.addActionListener(e -> {
                switchDay(date);
                tabs.setSelectedIndex(2);
            });
            column.add(heading, BorderLayout.NORTH);
            StringBuilder text = new StringBuilder();
            text.append("Sleep    ").append(data.bedtime).append(" - ").append(data.wakeTime).append("\n\n");
            // Put each class and task in a chronological list.
            java.util.TreeMap<Integer, StringBuilder> entries = new java.util.TreeMap<>();
            LocalTime origin = data.wake == null ? LocalTime.MIDNIGHT : data.wake;
            for (SchoolClass c : data.classes) {
                addCalendarEntry(entries, minutesFrom(origin, c.start),
                    c.start.format(TIME) + " - " + c.end.format(TIME) + "\n" + c.title);
            }
            if (data.completed == null) {
                for (StringBuilder entry : entries.values()) text.append(entry);
                text.append(data.tasks.size()).append(data.tasks.size() == 1 ? " task to plan" : " tasks to plan");
            } else {
                for (int j = 0; j < data.plan.size(); j++) {
                    CampusFlow.ScheduledTask t = data.plan.get(j);
                    String entry = "";
                    if (data.completed[j]) entry += "[Done] ";
                    else if (!t.scheduled) entry += "[!] ";
                    if (t.start != null) entry += t.start.format(TIME) + " - " + t.end.format(TIME) + "\n";
                    entry += t.name;
                    if (!t.scheduled && !data.completed[j]) entry += "\n" + t.reason;
                    if (!data.tasks.get(j).notes.isEmpty()) entry += "\nNote: " + data.tasks.get(j).notes;
                    addCalendarEntry(entries, t.start == null || !t.scheduled ? 1440 :
                        minutesFrom(origin, t.start), entry);
                }
                for (StringBuilder entry : entries.values()) text.append(entry);
            }
            JTextArea list = new JTextArea(text.toString().trim());
            list.setEditable(false);
            list.setLineWrap(true);
            list.setWrapStyleWord(true);
            list.setBackground(FIELD);
            list.setForeground(INK);
            list.setFont(new Font("SansSerif", Font.PLAIN, 12));
            list.setBorder(new EmptyBorder(6, 6, 6, 6));
            list.setCaretPosition(0);
            column.add(list, BorderLayout.CENTER);
            calendar.add(column);
            calendar.add(Box.createVerticalStrut(6));
        }
        calendar.revalidate();
        calendar.repaint();
    }

    private void addCalendarEntry(java.util.TreeMap<Integer, StringBuilder> entries, int minute, String text) {
        if (!entries.containsKey(minute)) entries.put(minute, new StringBuilder());
        entries.get(minute).append(text).append("\n\n");
    }

    private void generateWeek() {
        saveActiveDay();
        StringBuilder errors = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            DayData data = getDay(date);
            if (data.completed != null) continue;
            try { generateDay(data); }
            catch (RuntimeException | java.text.ParseException e) {
                errors.append(date.format(DATE)).append(": ").append(e.getMessage()).append("\n");
            }
        }
        loadingDay = true;
        restoreDay();
        loadingDay = false;
        updateWeekCalendar();
        tabs.setSelectedIndex(3);
        status.setText(errors.length() == 0 ? "Week generated." : "Some days need corrections.");
        if (errors.length() > 0) message(errors.toString());
    }

    private void addCustom() {
        String title = custom.getText().trim();
        if (title.isEmpty()) { custom.requestFocusInWindow(); return; }
        try { customMinutes.commitEdit(); addTask(title, (Integer) customMinutes.getValue()); custom.setText(""); }
        catch (java.text.ParseException e) { message("Enter a duration between 1 and 1440 minutes."); }
    }
    private void addTask(String title, int duration) {
        if (tasks.size() >= 100) { message("You can add up to 100 tasks."); return; }
        Task task = new Task(title, duration);
        task.duration.addChangeListener(e -> { if (tasks.contains(task)) invalidatePlan(); });
        tasks.add(task);
        refreshTasks();
    }
    private void refreshTasks() { refreshTasks(true); }

    private void refreshTasks(boolean changed) {
        if (changed) invalidatePlan();
        taskList.removeAll();
        count.setText(tasks.size() + (tasks.size()==1 ? " task added" : " tasks added"));
        if (tasks.isEmpty()) taskList.add(label("No tasks yet. Tap a quick-add option above.", 12, MUTED, false));
        for (int i=0; i<tasks.size(); i++) {
            Task task = tasks.get(i); final int index=i;
            JPanel row = new JPanel(new BorderLayout(6,0)); row.setBackground(FIELD);
            row.setBorder(new EmptyBorder(5,8,5,5)); row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 112));
            JLabel title = label((i+1)+". " + task.title, 13, INK, true); title.setToolTipText(task.title);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); actions.setOpaque(false);
            task.duration.setPreferredSize(new Dimension(62,28)); actions.add(task.duration);
            JButton up = button("↑", false); up.setMargin(new Insets(3,7,3,7)); up.setToolTipText("Move task earlier"); up.setEnabled(i>0);
            up.addActionListener(e -> { java.util.Collections.swap(tasks,index,index-1); refreshTasks(); }); actions.add(up);
            JButton remove = button("×", false); remove.setMargin(new Insets(3,7,3,7)); remove.setToolTipText("Remove " + task.title);
            remove.addActionListener(e -> { tasks.remove(task); refreshTasks(); }); actions.add(remove);
            JPanel details = stack();
            details.add(title);
            details.add(label(timingLabel(task), 11, MUTED, false));
            JButton timingButton = button("Time", false);
            timingButton.setToolTipText("Set a time restriction");
            timingButton.addActionListener(e -> {
                if (editTiming(task, isBlock(task))) refreshTasks();
            });
            actions.add(timingButton);
            JButton notesButton = button("Notes", false);
            notesButton.addActionListener(e -> editNotes(task));
            actions.add(notesButton);
            if (!task.notes.isEmpty()) {
                String preview = task.notes.replace('\n', ' ');
                if (preview.length() > 55) preview = preview.substring(0, 52) + "...";
                JLabel note = label("Note: " + preview, 11, MUTED, false);
                note.setToolTipText(task.notes);
                details.add(note);
            }
            task.duration.setEnabled(task.timing == null || !task.timing.fixed());
            row.add(details, BorderLayout.CENTER);
            row.add(actions, BorderLayout.SOUTH);
            taskList.add(row); taskList.add(Box.createVerticalStrut(5));
        }
        alignStacks(taskList); taskList.revalidate(); taskList.repaint();
    }

    private void editNotes(Task task) {
        JTextArea notes = new JTextArea(task.notes, 5, 30);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        if (JOptionPane.showConfirmDialog(this, new JScrollPane(notes), "Notes: " + task.title,
            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            task.notes = notes.getText().trim();
            refreshTasks(false);
            if (completed != null) showSchedule();
            updateWeekCalendar();
        }
    }

    private boolean isBlock(Task task) {
        return task.timing != null && task.timing.type == CampusFlow.TimingType.BLOCK;
    }

    private String timingLabel(Task task) {
        if (task.timing == null) return "Flexible";
        CampusFlow.TaskTiming timing = task.timing;
        switch (timing.type) {
            case LOCKED: return "Locked: " + timing.start.format(TIME) + " - " + timing.start.plusMinutes((Integer) task.duration.getValue()).format(TIME);
            case DEADLINE: return "Due by " + timing.end.format(TIME);
            case WINDOW: return timing.start.format(TIME) + " - " + timing.end.format(TIME);
            default: return "Unavailable: " + timing.start.format(TIME) + " - " + timing.start.plusMinutes((Integer) task.duration.getValue()).format(TIME);
        }
    }

    // Flexible is the default. Only show the extra fields when needed.
    private boolean editTiming(Task task, boolean block) {
        String[] options = block ? new String[] {"Unavailable"} :
            new String[] {"Flexible", "Locked start/end", "Deadline", "Time window"};
        JComboBox<String> mode = new JComboBox<>(options);
        JComboBox<String> from = timePicker(16, 0), until = timePicker(18, 0);
        JSpinner duration = minutes((Integer) task.duration.getValue());
        if (task.timing != null) {
            if (!block) mode.setSelectedIndex(task.timing.type.ordinal() + 1);
            if (task.timing.start != null) from.setSelectedItem(task.timing.start.format(TIME));
            if (task.timing.end != null) until.setSelectedItem(task.timing.end.format(TIME));
            else if (task.timing.fixed()) until.setSelectedItem(task.timing.start.plusMinutes((Integer) task.duration.getValue()).format(TIME));
        }
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.add(new JLabel("When does this need to happen?"));
        panel.add(mode);
        JLabel startLabel = new JLabel(block ? "Unavailable from" : "Start / available from");
        JLabel endLabel = new JLabel("Finish by");
        panel.add(startLabel); panel.add(from);
        panel.add(endLabel); panel.add(until);
        JLabel durationLabel = new JLabel("Duration (minutes)");
        panel.add(durationLabel); panel.add(duration);
        Runnable update = () -> {
            int choice = mode.getSelectedIndex();
            boolean showStart = block || choice == 1 || choice == 3;
            boolean showEnd = block || choice != 0;
            boolean fixed = block || choice == 1;
            durationLabel.setVisible(!fixed); duration.setVisible(!fixed);
            startLabel.setVisible(showStart); from.setVisible(showStart);
            endLabel.setVisible(showEnd); until.setVisible(showEnd);
            panel.revalidate();
            Window dialog = SwingUtilities.getWindowAncestor(panel);
            if (dialog != null) dialog.pack();
        };
        mode.addActionListener(e -> update.run());
        update.run();
        while (JOptionPane.showConfirmDialog(this, panel, task.title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                duration.commitEdit();
                int choice = mode.getSelectedIndex();
                CampusFlow.TaskTiming timing = null;
                if (block || choice == 1) {
                    LocalTime a = readTime(from), b = readTime(until);
                    if (a.equals(b)) {
                        message("Choose different start and end times.");
                        continue;
                    }
                    duration.setValue(minutesFrom(a, b));
                    timing = new CampusFlow.TaskTiming(block ? CampusFlow.TimingType.BLOCK :
                        CampusFlow.TimingType.LOCKED, a, b);
                }
                else if (choice == 2) timing = new CampusFlow.TaskTiming(CampusFlow.TimingType.DEADLINE, null, readTime(until));
                else if (choice == 3) timing = new CampusFlow.TaskTiming(CampusFlow.TimingType.WINDOW, readTime(from), readTime(until));
                if (choice == 3 && timing.start.equals(timing.end)) {
                    message("Choose different start and end times.");
                    continue;
                }
                task.timing = timing;
                task.duration.setValue(duration.getValue());
                return true;
            } catch (RuntimeException | java.text.ParseException e) {
                message("Check your time and duration.");
            }
        }
        return false;
    }

    // CHANGED: Use the task objects returned by the backend, not console text.
    private boolean generateSchedule() {
        saveActiveDay();
        if (activeDay.completed != null) {
            status.setText("This day's schedule is up to date.");
            return true;
        }
        try {
            generateDay(activeDay);
            loadingDay = true;
            restoreDay();
            loadingDay = false;
            updateWeekCalendar();
            status.setText("Schedule generated. Check off tasks as you finish.");
            return true;
        } catch (RuntimeException | java.text.ParseException e) {
            message(e.getMessage() == null ? "Check your times and task durations." : e.getMessage());
            return false;
        }
    }

    private void generateDay(DayData data) throws java.text.ParseException {
        LocalTime newBed = LocalTime.parse(data.bedtime.trim().toUpperCase(Locale.US), TIME);
        LocalTime newWake = LocalTime.parse(data.wakeTime.trim().toUpperCase(Locale.US), TIME);
        String[] names = new String[data.tasks.size()];
        int[] durations = new int[data.tasks.size()];
        CampusFlow.TaskTiming[] timings = new CampusFlow.TaskTiming[data.tasks.size()];
        for (int i = 0; i < data.tasks.size(); i++) {
            Task t = data.tasks.get(i);
            t.duration.commitEdit();
            names[i] = t.title;
            durations[i] = (Integer) t.duration.getValue();
            timings[i] = t.timing;
        }
        String newStudent = name.getText().trim();
        if (newStudent.isEmpty()) newStudent = "Student";
        data.plan = CampusFlow.scheduleCreator(newStudent, newBed, newWake,
            newWake, newWake, names, durations, newWake, timings, classBlocks(data));
        data.bed = newBed;
        data.wake = newWake;
        data.student = newStudent;
        data.lastStart = newWake;
        data.completed = new boolean[data.plan.size()];
    }

    // ADDED: Replan the unfinished tasks from a selected time.
    private void recoverDay() {
        if (completed == null) return;
        LocalTime now = LocalTime.now(SCHOOL_ZONE).withSecond(0).withNano(0);
        if (minutesFrom(wake, now) > minutesFrom(wake, bed)) now = wake;
        JComboBox<String> from = timePicker(now.getHour(), now.getMinute());
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(new JLabel("When can you start working again?"), BorderLayout.NORTH);
        panel.add(from, BorderLayout.CENTER);
        int choice = JOptionPane.showConfirmDialog(this, panel, "Recover my day",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;
        try {
            replanFrom(readTime(from));
            status.setText("Remaining tasks updated. Finished tasks were kept.");
        } catch (RuntimeException e) {
            message(e.getMessage());
        }
    }

    private void replanFrom(LocalTime from) {
        // Keep a list of the original positions so duplicate task names work too.
        ArrayList<Integer> pending = new ArrayList<>();
        for (int i = 0; i < plan.size(); i++) {
            if (!completed[i] || (tasks.get(i).timing != null && tasks.get(i).timing.fixed())) pending.add(i);
        }
        String[] names = new String[pending.size()];
        int[] durations = new int[pending.size()];
        CampusFlow.TaskTiming[] timings = new CampusFlow.TaskTiming[pending.size()];
        for (int i = 0; i < pending.size(); i++) {
            CampusFlow.ScheduledTask task = plan.get(pending.get(i));
            names[i] = task.name;
            durations[i] = task.duration;
            timings[i] = tasks.get(pending.get(i)).timing;
        }
        List<CampusFlow.ScheduledTask> updated = CampusFlow.scheduleCreator(
            student, bed, wake, wake, wake, names, durations, from, timings, classBlocks(activeDay));
        for (int i = 0; i < pending.size(); i++) {
            if (!completed[pending.get(i)]) plan.set(pending.get(i), updated.get(i));
        }
        lastStart = from;
        showSchedule();
        saveActiveDay();
        updateWeekCalendar();
    }

    // ADDED: Display unfinished tasks that fit in a short break.
    private void findFreeTime() {
        String[] options = {"10", "15", "20", "30", "45", "60", "90"};
        JComboBox<String> length = new JComboBox<>(options);
        length.setSelectedItem("30");
        LocalTime now = LocalTime.now(SCHOOL_ZONE).withSecond(0).withNano(0);
        JComboBox<String> from = timePicker(now.getHour(), now.getMinute());
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 5));
        form.add(new JLabel("Free from")); form.add(from);
        form.add(new JLabel("Minutes available")); form.add(length);
        if (JOptionPane.showConfirmDialog(this, form, "Free time finder",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        int available = Integer.parseInt(length.getSelectedItem().toString());
        StringBuilder matches = new StringBuilder();
        try {
            for (Task task : tasks) task.duration.commitEdit();
            LocalTime w = readTime(sleepEnd), b = readTime(sleepStart);
            LocalTime freeFrom = readTime(from);
            if (w.equals(b)) {
                message("Check your routine before finding free time.");
                return;
            }
            List<CampusFlow.TimeBlock> locked = classBlocks(activeDay);
            for (SchoolClass c : activeDay.classes) {
                if (minutesFrom(w, c.start) + minutesFrom(c.start, c.end) > minutesFrom(w, b)) {
                    message("Class times must be within waking hours.");
                    return;
                }
            }
            for (Task task : tasks) {
                if (task.timing != null && task.timing.fixed()) {
                    locked.add(new CampusFlow.TimeBlock(task.timing.start,
                        task.timing.start.plusMinutes((Integer) task.duration.getValue())));
                }
            }
            for (int i = 0; i < tasks.size(); i++) {
                Task task = tasks.get(i);
                int duration = (Integer) task.duration.getValue();
                if (completed != null && completed[i]) continue;
                if (CampusFlow.fitsInBreak(w, b, w, w, freeFrom, available, duration, task.timing, locked)) {
                    matches.append(task.title).append(" - ")
                        .append(duration).append(" min\n");
                }
            }
        } catch (RuntimeException | java.text.ParseException e) {
            message("Check your times and task durations first.");
            return;
        }
        if (matches.length() == 0) matches.append("No unfinished tasks fit in this amount of time.");
        JTextArea text = new JTextArea(matches.toString(), 8, 30);
        text.setEditable(false);
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(new JLabel("Choose one task that can start at the selected time."), BorderLayout.NORTH);
        panel.add(new JScrollPane(text), BorderLayout.CENTER);
        JOptionPane.showMessageDialog(this, panel, "Tasks that fit", JOptionPane.PLAIN_MESSAGE);
    }

    // ADDED: Save only the four routine times, not the student's name.
    private void saveRoutine() {
        try {
            LocalTime b = readTime(sleepStart), w = readTime(sleepEnd);
            if (w.equals(b)) {
                message("Bedtime and wake time must be different.");
                return;
            }
            // Validate the class times using the same scheduler.
            CampusFlow.scheduleCreator("Student", b, w, w, w, new String[0],
                new int[0], w, new CampusFlow.TaskTiming[0], classBlocks(activeDay));
            savedRoutine = new String[] {b.format(TIME), w.format(TIME)};
            savedClasses = new ArrayList<>(activeDay.classes);
            try {
                Preferences prefs = Preferences.userRoot().node("CampusFlowWeekly");
                prefs.put("bed", savedRoutine[0]);
                prefs.put("wake", savedRoutine[1]);
                prefs.putInt("classes", savedClasses.size());
                for (int i = 0; i < savedClasses.size(); i++) {
                    SchoolClass c = savedClasses.get(i);
                    prefs.put("name" + i, c.title);
                    prefs.put("start" + i, c.start.format(TIME));
                    prefs.put("end" + i, c.end.format(TIME));
                }
                prefs.flush();
                status.setText("Routine saved on this device.");
            } catch (SecurityException | BackingStoreException e) {
                status.setText("Routine saved for this session.");
            }
        } catch (RuntimeException e) {
            message("Check your routine: " + e.getMessage());
        }
    }

    private void loadRoutine(boolean showMessage) {
        if (savedRoutine == null) {
            try {
                Preferences prefs = Preferences.userRoot().node("CampusFlowWeekly");
                String b = prefs.get("bed", ""), w = prefs.get("wake", "");
                LocalTime.parse(b, TIME);
                LocalTime.parse(w, TIME);
                ArrayList<SchoolClass> classes = new ArrayList<>();
                for (int i = 0; i < prefs.getInt("classes", 0); i++) {
                    classes.add(new SchoolClass(prefs.get("name" + i, "Class"),
                        LocalTime.parse(prefs.get("start" + i, ""), TIME),
                        LocalTime.parse(prefs.get("end" + i, ""), TIME)));
                }
                savedRoutine = new String[] {b, w};
                savedClasses = classes;
            } catch (RuntimeException e) {
                if (showMessage) message("No saved routine is available.");
                return;
            }
        }
        sleepStart.setSelectedItem(savedRoutine[0]);
        sleepEnd.setSelectedItem(savedRoutine[1]);
        activeDay.classes = new ArrayList<>(savedClasses);
        refreshClasses();
        invalidatePlan();
        if (showMessage) status.setText("Saved routine loaded for this day.");
    }

    private static int minutesFrom(LocalTime from, LocalTime to) {
        return Math.floorMod((to.toSecondOfDay() - from.toSecondOfDay()) / 60, 1440);
    }

    private void invalidatePlan() {
        if (loadingDay || activeDay == null) return;
        if (completed != null) {
            completed = null;
            plan = new ArrayList<>();
            resetResults();
            status.setText("Plan changed. Generate your schedule again.");
        }
        saveActiveDay();
        updateWeekCalendar();
    }

    private void resetResults() {
        recover.setEnabled(false);
        summary.setText("Your day is waiting");
        score.setText("Schedule fit: --");
        progress.setText("");
        results.removeAll();
        emptyResults();
        results.revalidate();
        results.repaint();
    }

    // Display classes and scheduled tasks in time order.
    private void showSchedule() {
        results.removeAll();
        results.add(resultCard("FIXED", "Sleep", bed.format(TIME) + " - " + wake.format(TIME), MUTED));
        results.add(Box.createVerticalStrut(6));
        List<SchoolClass> classes = new ArrayList<>(activeDay.classes);
        classes.sort((a, b) -> Integer.compare(minutesFrom(wake, a.start), minutesFrom(wake, b.start)));
        int classIndex = 0;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < plan.size(); i++) {
            if (!completed[i] && plan.get(i).scheduled) order.add(i);
        }
        order.sort((a, b) -> Integer.compare(minutesFrom(wake, plan.get(a).start),
                                             minutesFrom(wake, plan.get(b).start)));
        for (int i : order) {
            CampusFlow.ScheduledTask task = plan.get(i);
            while (classIndex < classes.size() &&
                minutesFrom(wake, classes.get(classIndex).start) <= minutesFrom(wake, task.start)) {
                addClassCard(classes.get(classIndex++));
            }
            addTaskCard(i);
        }
        while (classIndex < classes.size()) addClassCard(classes.get(classIndex++));
        for (int i = 0; i < plan.size(); i++) {
            if (!completed[i] && !plan.get(i).scheduled) addTaskCard(i);
        }
        for (int i = 0; i < plan.size(); i++) {
            if (completed[i]) addTaskCard(i);
        }
        updateProgress();
        alignStacks(results);
        results.revalidate();
        results.repaint();
    }

    private void addClassCard(SchoolClass c) {
        results.add(resultCard("CLASS", c.title, c.start.format(TIME) + " - " + c.end.format(TIME), MUTED));
        results.add(Box.createVerticalStrut(6));
    }

    private void addTaskCard(int index) {
        CampusFlow.ScheduledTask task = plan.get(index);
        Task inputTask = tasks.get(index);
        boolean block = isBlock(inputTask);
        boolean fixed = inputTask.timing != null && inputTask.timing.fixed();
        String time = task.start != null ? task.start.format(TIME) + " - " + task.end.format(TIME) : "";
        if (!task.scheduled && !completed[index]) time = task.reason + (time.isEmpty() ? "" : " (" + time + ")");
        if (completed[index]) time = "Completed" + (time.isEmpty() ? "" : " | " + time);
        JPanel card = resultCard(completed[index] ? "DONE" : !task.scheduled ? "!" : fixed ? "FIXED" : "TASK",
            task.name + " (" + task.duration + " min)", time, !task.scheduled && !completed[index] ? WARN : fixed ? MUTED : ACCENT);
        card.setToolTipText(timingLabel(inputTask));
        if (!inputTask.notes.isEmpty()) {
            JButton notes = button("View notes", false);
            notes.addActionListener(e -> editNotes(inputTask));
            card.add(notes, BorderLayout.SOUTH);
            card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 102));
        }
        if (!block) {
            JCheckBox check = new JCheckBox("Done", completed[index]);
            check.setOpaque(false);
            check.setForeground(INK);
            check.addActionListener(e -> {
                completed[index] = check.isSelected();
                if (!check.isSelected()) {
                    CampusFlow.ScheduledTask reopened = plan.get(index);
                    if (!fixed) {
                        reopened.scheduled = false;
                        reopened.start = null;
                        reopened.end = null;
                        reopened.reason = "Reopened - recover your day";
                    } else if (minutesFrom(wake, reopened.start) < minutesFrom(wake, lastStart)) {
                        reopened.scheduled = false;
                        reopened.reason = "Locked start time has passed";
                    }
                    if (!reopened.scheduled) status.setText("Task reopened. Use Recover my day to find a new time.");
                }
                showSchedule();
                saveActiveDay();
                updateWeekCalendar();
            });
            card.add(check, BorderLayout.EAST);
        }
        results.add(card);
        results.add(Box.createVerticalStrut(6));
    }

    private void updateProgress() {
        int done = 0, fitted = 0, pending = 0, total = 0;
        List<CampusFlow.ScheduledTask> remaining = new ArrayList<>();
        for (int i = 0; i < plan.size(); i++) {
            if (isBlock(tasks.get(i))) continue;
            total++;
            if (completed[i]) done++;
            else {
                pending++;
                remaining.add(plan.get(i));
                if (plan.get(i).scheduled) fitted++;
            }
        }
        summary.setText(fitted + " of " + pending + " remaining tasks fit");
        score.setText("Schedule fit: " + CampusFlow.scheduleScore(remaining) + "%");
        progress.setText(done + " of " + total + " tasks completed");
    }

    private void emptyResults() {
        results.add(resultCard("01", "Your tasks will appear here", "Add a task in the Tasks tab.", MUTED));
    }
    private void message(String text) { JOptionPane.showMessageDialog(this,text,"Check your input",JOptionPane.WARNING_MESSAGE); }
    private static JPanel resultCard(String marker,String title,String time,Color accent) {
        JPanel row=new JPanel(new BorderLayout(10,0)); row.setBackground(FIELD); row.setBorder(new EmptyBorder(10,10,10,10));
        JLabel tag=label(marker,12,accent,true); tag.setPreferredSize(new Dimension(42,20)); row.add(tag,BorderLayout.WEST);
        JPanel detail=stack(); JLabel titleLabel=label(title,14,INK,true); titleLabel.setToolTipText(title);
        detail.add(titleLabel); detail.add(Box.createVerticalStrut(4)); detail.add(label(time,12,MUTED,false)); row.add(detail,BorderLayout.CENTER);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE,72)); return row;
    }
    private static void alignStacks(Container container) {
        boolean vertical = container.getLayout() instanceof BoxLayout;
        for (Component c : container.getComponents()) {
            if (vertical && c instanceof JComponent) ((JComponent)c).setAlignmentX(Component.LEFT_ALIGNMENT);
            if (c instanceof JPanel) alignStacks((Container)c);
        }
    }
    private static JPanel stack() { JPanel p=new JPanel(); p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS)); p.setOpaque(false); p.setAlignmentX(Component.LEFT_ALIGNMENT); return p; }
    private static JPanel section(String title,String subtitle) {
        JPanel p=stack(); p.setOpaque(true); p.setBackground(PANEL); p.setBorder(new EmptyBorder(10,10,10,10));
        p.add(label(title,18,INK,true)); p.add(Box.createVerticalStrut(4)); p.add(label(subtitle,12,MUTED,false)); p.add(Box.createVerticalStrut(12)); return p;
    }
    private static JLabel label(String text,int size,Color color,boolean bold) {
        JLabel l=new JLabel(text); l.setForeground(color); l.setFont(new Font("SansSerif",bold?Font.BOLD:Font.PLAIN,size)); l.setAlignmentX(Component.LEFT_ALIGNMENT); return l;
    }
    private static JPanel labeled(String text,JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 3));
        p.setOpaque(false);
        p.add(label(text, 12, MUTED, true), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }
    private static JButton button(String text,boolean primary) {
        JButton b=new JButton(text); b.setFont(new Font("SansSerif",Font.BOLD,13)); b.setBackground(primary?ACCENT:FIELD); b.setForeground(primary?BG:INK);
        b.setOpaque(true); b.setContentAreaFilled(true); b.setBorder(new EmptyBorder(7,9,7,9)); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); return b;
    }
    private static void styleField(JTextField f) {
        f.setBackground(FIELD); f.setForeground(INK); f.setCaretColor(INK); f.setBorder(new EmptyBorder(7,8,7,8)); f.setFont(new Font("SansSerif",Font.PLAIN,14));
    }
    private static JSpinner minutes(int initial) {
        JSpinner s=new JSpinner(new SpinnerNumberModel(initial,1,1440,5));
        JSpinner.NumberEditor editor=new JSpinner.NumberEditor(s,"0"); s.setEditor(editor); styleField(editor.getTextField()); return s;
    }
    private static JComboBox<String> timePicker(int hour,int minute) {
        JComboBox<String> box=new JComboBox<>(); for(int m=0;m<1440;m+=15) box.addItem(LocalTime.MIDNIGHT.plusMinutes(m).format(TIME));
        box.setEditable(true); box.setMaximumRowCount(8); box.setSelectedItem(LocalTime.of(hour,minute).format(TIME)); box.setBackground(FIELD); box.setForeground(INK);
        if(box.getEditor().getEditorComponent() instanceof JTextField) styleField((JTextField)box.getEditor().getEditorComponent());
        box.setMaximumSize(new Dimension(Integer.MAX_VALUE,34)); return box;
    }
    private static LocalTime readTime(JComboBox<String> combo) { return LocalTime.parse(combo.getEditor().getItem().toString().trim().toUpperCase(Locale.US),TIME); }
    private static JScrollPane scroll(Component p) {
        // Keep the form as wide as the viewport even when a task has a long name.
        JScrollPane s = new JScrollPane();
        s.setViewport(new JViewport() {
            @Override public void doLayout() {
                super.doLayout();
                Component view = getView();
                if (view != null) view.setSize(getWidth(), Math.max(getHeight(), view.getPreferredSize().height));
            }
        });
        s.setViewportView(p);
        s.setBorder(null);
        s.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        s.getViewport().setBackground(BG); s.getVerticalScrollBar().setUnitIncrement(16); return s;
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> { UIManager.put("Button.select",FIELD.brighter()); new CampusFlowUI().setVisible(true); });
    }
}
