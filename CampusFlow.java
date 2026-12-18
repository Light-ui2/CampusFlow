import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;


public class CampusFlow {

    // Formatter to handle inputs like "10:00 PM", "8:30 AM", "8am", "8:00am", etc.
    private static final DateTimeFormatter TIME_FORMATTER = 
        new DateTimeFormatterBuilder()
            .appendPattern("h[:mm]a")
            .parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
            .toFormatter(Locale.US)
            .withResolverStyle(ResolverStyle.STRICT);
            
    private static final DateTimeFormatter DISPLAY_FORMATTER =
    DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    

    // Helper class to represent time blocks
    static class TimeBlock {
        LocalTime start;
        LocalTime end;

        TimeBlock(LocalTime start, LocalTime end) {
            this.start = start;
            this.end = end;
        }

        public boolean overlaps(LocalTime time) {
            if (start.equals(end)) return false; // No class on this day.
            if (start.isBefore(end)) {
                return !time.isBefore(start) && time.isBefore(end);
            } else { // Handles overnight blocks (e.g., 10:00 PM to 6:00 AM)
                return !time.isBefore(start) || time.isBefore(end);
            }
        }
    }
    
    
    static class ScheduledTask {
        String name;
        LocalTime start;
        LocalTime end;
        int duration;
        boolean scheduled;
        String reason = "Not enough available time";
        
        ScheduledTask(String name, LocalTime start, LocalTime end,
                    int duration, boolean scheduled) {
            this.name = name;
            this.start = start;
            this.end = end;
            this.duration = duration;
            this.scheduled = scheduled;
        }
    }

    //optional time restrictions. Null = flexible
    enum TimingType { LOCKED, DEADLINE, WINDOW, BLOCK }


    static class TaskTiming {
        final TimingType type;
        final LocalTime start;
        final LocalTime end;
        
        TaskTiming(TimingType type, LocalTime start, LocalTime end) {
            this.type = type;
            this.start = start;
            this.end = end;
        }
    
    boolean fixed() { 
        return type == TimingType.LOCKED || type == TimingType.BLOCK;
        }
    }
    
    public static void main(String[] args) {
        Scanner input = new Scanner(System.in);
        
        int score = 0;
        
        System.out.println("Welcome to Campus Flow! In this game we will ask you questions relating what you need to get done in the following day and create an effective schedule you can follow for said day.\n");

        System.out.print("What is your name? (First & Last): ");
        String name = input.nextLine();

        // 1. Gather fixed schedule times with validation
        LocalTime sleepStart = getValidTime(input, "What time do you go to sleep? (e.g., 11:00 PM): ");
        LocalTime sleepEnd = getValidTime(input, "What time do you wake up? (e.g., 7:00 AM): ");
        
        
        LocalTime classStart = getValidTime(input, "What time does your class start? (e.g., 9:00 AM): ");
        LocalTime classEnd = getValidTime(input, "What time does your class end? (e.g., 2:00 PM): ");
        
        
        while (!validFixedTimes(sleepStart, sleepEnd, classStart, classEnd)) {
            System.out.println("Invalid schedule. Please enter your times again.");
            sleepStart = getValidTime(input, "Bedtime: ");
            sleepEnd = getValidTime (input, "Wake-up time: ");
            classStart = getValidTime(input, "class starts: ");
            classEnd = getValidTime (input, "Class ends: ");
        }
        
        // 2. Gather list of tasks and their durations
        int numTasks = getValidInt(input, 
            "\nHow many tasks do you need to fit in today? ", 0, 100);
            
        String[] taskNames = new String[numTasks];
        int[] taskDurations = new int[numTasks]; //in minutes
        
        for (int i = 0; i < numTasks; i++) {
            System.out.println("\n--- Task " + (i + 1) + " ---");
            System.out.print("Task description/name: ");
            taskNames[i] = input.nextLine();
            
            taskDurations[i] = getValidInt (input,
                "How many minutes will this take? (e.g., 30, 60, 90): ", 1, 1440);
        }

        // 3. Build and display schedule
        List<ScheduledTask> schedule = scheduleCreator(name, sleepStart, sleepEnd,
            classStart, classEnd, taskNames, taskDurations);
        score = scheduleScore(schedule);
        System.out.println("Schedule fit: " + score + "%");
        
        input.close();
    }

    
    // Prompts user until a valid time string is entered
    private static LocalTime getValidTime(Scanner input, String prompt) {
        while (true) {
            System.out.print(prompt);
            String inputTime = input.nextLine().trim().toUpperCase(Locale.US)
                .replace(" ", ""); 
            try {
                return LocalTime.parse(inputTime, TIME_FORMATTER);
            } catch (DateTimeParseException e) {
                System.out.println("  Invalid format! Please use formats like '8:00 AM', '8:30pm', or '8am'.");
            }
        }
    }

    //Checks numerical input.
    private static int getValidInt(Scanner input, String prompt, int min, int max) {
        while (true) {
            System.out.print(prompt);
            try {
                int number = Integer. parseInt(input.nextLine().trim());
                if (number >= min && number <= max) {
                    return number;
                }
            } catch (NumberFormatException e) {
                // Ask again if the input is not a number.
            }
            System.out.println("Enter a number between " + min + " and " + max + ".");
        }   
    }
    
    // Returns the schedule while still printing it.
    public static List<ScheduledTask> scheduleCreator(String name,
            LocalTime sleepStart, LocalTime sleepEnd,
            LocalTime classStart, LocalTime classEnd,
            String[] taskNames, int[] taskDurations) {
                
        return scheduleCreator(name, sleepStart, sleepEnd, classStart, classEnd,
            taskNames, taskDurations, sleepEnd);
    }
    
    // Start later in the day when the student needs to replan
    public static List<ScheduledTask> scheduleCreator(String name,
            LocalTime sleepStart, LocalTime sleepEnd,
            LocalTime classStart, LocalTime classEnd,
            String[] taskNames, int[] taskDurations, LocalTime startFrom) {
                
        return scheduleCreator(name, sleepStart, sleepEnd, classStart, classEnd,
            taskNames, taskDurations, startFrom, new TaskTiming[taskNames.length]);        
    }
    
    //Same schedule but with optional restrictions for each task.
    public static List<ScheduledTask> scheduleCreator(String name,
            LocalTime sleepStart, LocalTime sleepEnd,
            LocalTime classStart, LocalTime classEnd,
            String[] taskNames, int[] taskDurations, LocalTime startFrom,
            TaskTiming[] timings) {
            
        return scheduleCreator(name, sleepStart, sleepEnd, classStart, classEnd,
            taskNames, taskDurations, startFrom, timings, new ArrayList<TimeBlock>());
    }

    // The weekly planner can reserve more than one class in a day.
    public static List<ScheduledTask> scheduleCreator(String name,
            LocalTime sleepStart, LocalTime sleepEnd,
            LocalTime classStart, LocalTime classEnd,
            String[] taskNames, int[] taskDurations, LocalTime startFrom,
            TaskTiming[] timings, List<TimeBlock> extraClasses) {

        //validate inputs from either the console or UI.
        if (!validFixedTimes(sleepStart, sleepEnd, classStart, classEnd)) {
            throw new IllegalArgumentException("Invalid sleep or class times.");
        }
        if (taskNames.length != taskDurations.length || taskNames.length != timings.length) {
            throw new IllegalArgumentException("Task data does not match.");
        }
        for (int duration : taskDurations) {
            if (duration < 1 || duration > 1440) {
                throw new IllegalArgumentException("Invalid task duration.");
            }
        }
        
        //Count minutes from wake-up until bedtime
        int awakeMinutes = minutesBetween(sleepEnd, sleepStart);
        int currentMinute = minutesBetween(sleepEnd, startFrom);
        if (currentMinute > awakeMinutes) {
            throw new IllegalArgumentException("Choose a time between wake-up and bedtime.");
        }
        
        List<ScheduledTask> schedule = new ArrayList<>();
        
        System.out.println("\n==========================================");
        System.out.println("          CAMPUS FLOW SCHEDULE           ");
        System.out.println("          Student: " + name);
        System.out.println("==========================================");
        System.out.println("Sleep Time : " + sleepStart.format(DISPLAY_FORMATTER) + " - " + sleepEnd.format(DISPLAY_FORMATTER));
        if (!classStart.equals(classEnd)) {
            System.out.println("Class Time : " + classStart.format(DISPLAY_FORMATTER) + " - " + classEnd.format(DISPLAY_FORMATTER));
        }
        for (TimeBlock schoolClass : extraClasses) {
            System.out.println("Class Time : " + schoolClass.start.format(DISPLAY_FORMATTER)
                + " - " + schoolClass.end.format(DISPLAY_FORMATTER));
        }
        System.out.println("------------------------------------------");
        System.out.println("AUTOMATICALLY GENERATED TASK SCHEDULE:");

        TimeBlock sleepBlock = new TimeBlock(sleepStart, sleepEnd);
        TimeBlock classBlock = new TimeBlock(classStart, classEnd);
        
        List<TimeBlock> occupied = new ArrayList<>();
        for (TimeBlock schoolClass : extraClasses) {
            int classMinute = minutesBetween(sleepEnd, schoolClass.start);
            int classDuration = minutesBetween(schoolClass.start, schoolClass.end);
            if (classDuration == 0 || classMinute + classDuration > awakeMinutes ||
                    overlapsWithFixedBlocks(schoolClass.start, schoolClass.end,
                        sleepBlock, classBlock, occupied)) {
                throw new IllegalArgumentException("Class times overlap or fall outside waking hours.");
            }
            occupied.add(schoolClass);
        }
        // Store results by original task index even when scheduling out of order.
        for (int i = 0; i < taskNames.length; i++) {
            schedule.add(new ScheduledTask(taskNames[i], null, null, taskDurations[i], false));
        }
        // Reserve locked tasks and unavailable periods first.
        for (int i = 0; i < taskNames.length; i++) {
            TaskTiming timing = timings[i];
            if (timing == null || !timing.fixed()) continue;
            if (timing.start == null) throw new IllegalArgumentException("choose a start time for " + taskNames[i]);
            int minute = minutesBetween(sleepEnd, timing.start);
            int endMinute = minute + taskDurations[i];
            LocalTime proposedEnd = timing.start.plusMinutes(taskDurations[i]);
            if(endMinute > awakeMinutes || overlapsWithFixedBlocks(timing.start,
                    proposedEnd, sleepBlock, classBlock, occupied)) {
                throw new IllegalArgumentException("Locked time conflicts with another commitment: " + taskNames[i]);
            }
            occupied.add(new TimeBlock(timing.start, proposedEnd));
            ScheduledTask task = schedule.get(i);
            task.start = timing.start;
            task.end = proposedEnd;
            task.scheduled = timing.type == TimingType.BLOCK || minute >= currentMinute;
            if (!task.scheduled) task.reason = "Locked start time has passed";
        }
        
        // Restricted taks go first, with the earliest deadline first.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < timings.length; i++) {
            TaskTiming timing = timings[i];
            if (timing == null || timing.fixed()) continue;
            if (timing.end == null) throw new IllegalArgumentException("Choose an end time for " + taskNames[i]);
            int latest = minutesBetween(sleepEnd, timing.end);
            int earliest = timing.type == TimingType.WINDOW && timing.start != null
                ? minutesBetween(sleepEnd, timing.start) : 0;
            if (latest > awakeMinutes || latest <= earliest ||
                (timing.type == TimingType.WINDOW && timing.start == null)) {
                    throw new IllegalArgumentException("Invalid time limit for " + taskNames[i]);
            }
            order.add(i);
        }
        order.sort((a,b) -> Integer.compare(minutesBetween(sleepEnd, timings[a].end),
                                            minutesBetween(sleepEnd, timings[b].end)));
        for (int i = 0; i < timings.length; i++) {
            if (timings[i] == null) order.add(i);
        }                                    
        
        // Keep the existing search loop, but respect each task time limits.
        int recoveryMinute = currentMinute;
        for (int i : order) {
            int durationMinutes = taskDurations[i];
            boolean scheduled = false;
            TaskTiming timing = timings[i];
            int earliest = timing == null ? currentMinute : recoveryMinute;
            int latest = awakeMinutes;
            if (timing != null) {
                latest = minutesBetween(sleepEnd, timing.end);
                if (timing.type == TimingType.WINDOW) {
                    earliest = Math.max(earliest, minutesBetween(sleepEnd, timing.start));
                }
            }
            for (int minute = earliest;
                minute + durationMinutes <= latest; minute++) {
                int endMinute = minute + durationMinutes;
                LocalTime proposedStart = sleepEnd.plusMinutes(minute);
                LocalTime proposedEnd= proposedStart.plusMinutes(durationMinutes);
                if (overlapsWithFixedBlocks(proposedStart, proposedEnd, sleepBlock, classBlock, occupied)) {
                    continue;
                }
                schedule.set(i, new ScheduledTask(taskNames[i], proposedStart,
                    proposedEnd, durationMinutes, true));
                // Reseve a 10 minute gap between automatic placed tasks.
                occupied.add(new TimeBlock(sleepEnd.plusMinutes(Math.max(0, minute - 10)),
                    sleepEnd.plusMinutes(Math.min(awakeMinutes, endMinute + 10))));
                if  (timing == null) currentMinute = endMinute + 10;
                scheduled = true;
                break;
            }
            if (!scheduled && timing != null) {
                schedule.get(i).reason = "No available time within the restriction";
            }
        }
        
        for (int i = 0; i < schedule.size(); i++) {
            ScheduledTask task = schedule.get(i);
            if (task.scheduled) {
                System.out.println("  [ ] " + task.start.format(DISPLAY_FORMATTER) + " - "
                    + task.end.format(DISPLAY_FORMATTER) + " : " + task.name
                    + " (" + task.duration + " mins)");
            } else {
                System.out.println("  [!] COULD NOT FIT: " + task.name + " - " + task.reason);
            }
        } 
        
        System.out.println("==========================================\n");
        return schedule;
    }
    
    // Percentage of requested task minutes that fit in the schedule.
    public static int scheduleScore(List<ScheduledTask> schedule) {
        int total = 0;
        int fitted = 0;
        for (ScheduledTask task : schedule) {
            total += task.duration;
            if (task.scheduled) {
                fitted += task.duration;
            }
        }
        if (total == 0) {
            return 100;
        }
        return (int) Math.round(100.0 * fitted / total);
    }    
    
    //Check each minute even if a task crosses midnight.
    private static boolean overlapsWithFixedBlocks(LocalTime start, LocalTime end,
                                                    TimeBlock sleep, TimeBlock classB) {
        LocalTime temp = start;
        int duration = minutesBetween(start, end);
        
        for (int i = 0; i < duration; i++) {
            if (sleep.overlaps(temp) || classB.overlaps(temp)) {
                return true;
            }
            temp = temp.plusMinutes(1);
        }
        return false;                 
    }
    
    // Checks the blocks reserved by other tasks.
    private static boolean overlapsWithFixedBlocks(LocalTime start, LocalTime end,
            TimeBlock sleep, TimeBlock classB, List<TimeBlock> occupied) {
        TimeBlock proposed = new TimeBlock(start, end);
        for (TimeBlock block : occupied) {
            if (block.overlaps(start) || proposed.overlaps(block.start)) return true;
        }
        return overlapsWithFixedBlocks(start,end, sleep, classB);
    }
    
    // Free time finder checks wheter a task can start right now.
    public static boolean fitsInBreak(LocalTime wake, LocalTime bed,
            LocalTime classStart, LocalTime classEnd, LocalTime from, int available,
            int duration, TaskTiming timing, List<TimeBlock> locked) {
        if (!validFixedTimes(bed, wake, classStart,classEnd) || duration <= 0
                || duration > available || (timing != null && timing.fixed())) return false;
        int minute = minutesBetween(wake, from);
        int finish = minute + duration;
        if (finish > minutesBetween(wake, bed)) return false;
        if (timing != null) {
            if (timing.end == null) return false;
            int latest = minutesBetween(wake, timing.end);
            if (latest > minutesBetween(wake, bed) || finish > latest) return false;
            if (timing.type == TimingType.WINDOW && (timing.start == null ||
                    minute < minutesBetween(wake, timing. start))) return false;
        }
        return !overlapsWithFixedBlocks(from, from.plusMinutes(duration),
            new TimeBlock(bed,wake), new TimeBlock(classStart, classEnd), locked); 
    }
    
    
    // Calculate the forward time difference, including midnight.
    private static int minutesBetween(LocalTime start, LocalTime end) {
        int minutes = end.toSecondOfDay() / 60 - start.toSecondOfDay() / 60;
        return Math.floorMod(minutes,1440);
    }
    
    // Make sure class fits within the students waking hours.
    private static boolean validFixedTimes(LocalTime sleepStart, LocalTime sleepEnd,
                                            LocalTime classStart, LocalTime classEnd) {
        int awakeMinutes = minutesBetween(sleepEnd, sleepStart);
        int classOffset = minutesBetween(sleepEnd, classStart);
        int classDuration = minutesBetween(classStart, classEnd);
        
        return awakeMinutes > 0 && (classDuration == 0
            || classOffset + classDuration <= awakeMinutes);
            
    }
}    