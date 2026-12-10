
package com.smartcampus.smart_campus;

import java.util.ArrayList;

class Campus {
    private String campusName;
    private String location;
    private int studentCapacity;
    private int collegeCode;
    private ArrayList<Building> buildings;

    Campus(String campusName, String location, int studentCapacity,
           int collegeCode, ArrayList<Building> buildings) {
        this.campusName = campusName;
        this.location = location;
        this.studentCapacity = studentCapacity;
        this.collegeCode = collegeCode;
        this.buildings = buildings;
    }

    public String getCampusName() {
        return campusName;
    }

    public String getLocation() {
        return location;
    }

    public int getStudentCapacity() {
        return studentCapacity;
    }

    public int getCollegeCode() {
        return collegeCode;
    }

    public ArrayList<Building> getBuildings() {
        return buildings;
    }

    public void display() {
        System.out.println(campusName);
        System.out.println("Address: " + location);
        System.out.println("Capacity: " + studentCapacity);
        System.out.println("College Code: " + collegeCode);

        for (Building building : buildings) {
            building.display();
        }
    }
}

class Building {
    private String buildingName;
    private ArrayList<Floor> floors;

    Building(String buildingName, ArrayList<Floor> floors) {
        this.buildingName = buildingName;
        this.floors = floors;
    }

    public String getBuildingName() {
        return buildingName;
    }

    public ArrayList<Floor> getFloors() {
        return floors;
    }

    public void display() {
        System.out.println(buildingName);

        for (Floor floor : floors) {
            floor.display();
        }
    }
}

class Floor {
    private int floorNo;
    private ArrayList<Room> rooms;

    Floor(int floorNo, ArrayList<Room> rooms) {
        this.floorNo = floorNo;
        this.rooms = rooms;
    }

    public int getFloorNo() {
        return floorNo;
    }

    public ArrayList<Room> getRooms() {
        return rooms;
    }

    public void display() {
        System.out.println("Floor No: " + floorNo);

        for (Room room : rooms) {
            room.display();
        }
    }
}

class Room {
    private int roomNo;
    private int lights;
    private int fans;
    private int door;
    private int window;
    private int cctv;

    Room(int roomNo, int lights, int fans, int door,
         int window, int cctv) {

        this.roomNo = roomNo;
        setLights(lights);
        setFans(fans);
        setDoors(door);
        setWindows(window);
        setCctvs(cctv);
    }

    static String lightsError(Integer lights) {
        if (lights == null || lights <= 0) {
            return "Lights must be greater than 0";
        }
        return null;
    }

    static String fansError(Integer fans) {
        if (fans == null || fans < 1 || fans > 9) {
            return "Fans must be between 1 and 9";
        }
        return null;
    }

    static String cctvError(Integer cctv) {
        if (cctv == null || cctv < 1 || cctv > 7) {
            return "CCTV must be between 1 and 7";
        }
        return null;
    }

    static String doorsError(Integer doors) {
        if (doors == null || doors < 0) {
            return "Doors must be zero or greater";
        }
        return null;
    }

    static String windowsError(Integer windows) {
        if (windows == null || windows < 0) {
            return "Windows must be zero or greater";
        }
        return null;
    }

    public int getRoomNos() {
        return roomNo;
    }

    public int getLights() {
        return lights;
    }

    public int getFans() {
        return fans;
    }

    public int getDoors() {
        return door;
    }

    public int getWindows() {
        return window;
    }

    public int getCctvs() {
        return cctv;
    }

    public void setLights(int lights) {
        String error = lightsError(lights);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.lights = lights;
    }

    public void setFans(int fans) {
        String error = fansError(fans);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.fans = fans;
    }

    public void setDoors(int doors) {
        String error = doorsError(doors);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.door = doors;
    }

    public void setWindows(int windows) {
        String error = windowsError(windows);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.window = windows;
    }

    public void setCctvs(int cctv) {
        String error = cctvError(cctv);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.cctv = cctv;
    }

    public void display() {
        System.out.println("Room No: " + roomNo);
        System.out.println("Lights: " + lights);
        System.out.println("Fans: " + fans);
        System.out.println("Doors: " + door);
        System.out.println("Windows: " + window);
        System.out.println("CCTV: " + cctv);
    }
}

class Classroom extends Room {
    private int capacityOfStudents;
    private String className;
    private String teachingBoard;
    private boolean projector;

    Classroom(int roomNo, int lights, int fans, int door,
              int window, int cctv, int capacityOfStudents,
              String className, String teachingBoard,
              boolean projector) {

        super(roomNo, lights, fans, door, window, cctv);

        setCapacityOfStudents(capacityOfStudents);
        setClassNames(className);
        setTeachingBoards(teachingBoard);
        setProjectores(projector);
    }

    public int getCapacityOfStudents() {
        return capacityOfStudents;
    }

    public String getClassName() {
        return className;
    }

    public String getTeachingBoards() {
        return teachingBoard;
    }

    public boolean getProjecters() {
        return projector;
    }

    static String capacityError(Integer capacity) {
        if (capacity == null || capacity < 1 || capacity > 100) {
            return "Capacity must be between 1 and 100";
        }
        return null;
    }

    static String classNameError(String className) {
        if (className == null || className.trim().isEmpty()) {
            return "Class name is required";
        }
        if (className.trim().length() > 50) {
            return "Class name must be at most 50 characters";
        }
        return null;
    }

    static String normalizedTeachingBoard(String teachingBoard) {
        if (teachingBoard == null) {
            return null;
        }
        String trimmed = teachingBoard.trim();
        if (trimmed.equalsIgnoreCase("black board")) {
            return "Black Board";
        }
        if (trimmed.equalsIgnoreCase("white board")) {
            return "White Board";
        }
        if (trimmed.equalsIgnoreCase("smart board")) {
            return "Smart Board";
        }
        return null;
    }

    static String teachingBoardError(String teachingBoard) {
        if (normalizedTeachingBoard(teachingBoard) == null) {
            return "Teaching board must be Black Board, White Board, or Smart Board";
        }
        return null;
    }

    public void setCapacityOfStudents(int capacity) {
        String error = capacityError(capacity);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.capacityOfStudents = capacity;
    }

    public void setClassNames(String className) {
        String error = classNameError(className);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        this.className = className.trim();
    }

    public void setTeachingBoards(String teachingBoard) {
        String normalized = normalizedTeachingBoard(teachingBoard);
        if (normalized == null) {
            throw new IllegalArgumentException(
                    "Teaching board must be Black Board, White Board, or Smart Board");
        }
        this.teachingBoard = normalized;
    }

    public void setProjectores(boolean projector) {
        this.projector = projector;
    }

    @Override
    public void display() {
        super.display();
        System.out.println("Capacity: " + capacityOfStudents);
        System.out.println("Class Name: " + className);
        System.out.println("Teaching Board: " + teachingBoard);
        System.out.println("Projector: " + projector);
    }
}

class Computer {
    private int computerNO;
    private int ram;
    private int storage;
    private String processor;

    Computer(int computerNO, int ram, int storage, String processor) {
        this.computerNO = computerNO;
        this.ram = ram;
        this.storage = storage;
        this.processor = processor;
    }

    public int getComputerNO() {
        return computerNO;
    }

    public int getRam() {
        return ram;
    }

    public int getStorage() {
        return storage;
    }

    public String getProcessor() {
        return processor;
    }

    public void display() {
        System.out.println("Computer No: " + computerNO);
        System.out.println(ram + " GB RAM");
        System.out.println(storage + " GB Storage");
        System.out.println(processor);
    }
}

class Lab extends Room {
    private String labName;
    private int capacityOfStudents;
    private ArrayList<Computer> computers;

    Lab(int roomNo, int lights, int fans, int door,
        int window, int cctv, String labName,
        int capacityOfStudents, ArrayList<Computer> computers) {

        super(roomNo, lights, fans, door, window, cctv);

        this.labName = labName;
        this.capacityOfStudents = capacityOfStudents;
        this.computers = computers;
    }

    public String getLabName() {
        return labName;
    }

    public int getCapacityOfStudents() {
        return capacityOfStudents;
    }

    public ArrayList<Computer> getComputers() {
        return computers;
    }

    @Override
    public void display() {
        super.display();
        System.out.println("Lab Name: " + labName);
        System.out.println("Capacity: " + capacityOfStudents);

        for (Computer computer : computers) {
            computer.display();
        }
    }
}

public class college {

    // Creates actual sample campus data for Spring Boot
   

public static Campus createCampus() {

    // ================= UG BUILDING =================

    ArrayList<Floor> ugFloors = new ArrayList<>();

    // UG Ground Floor (Sample rooms)
    ArrayList<Room> ugGroundRooms = new ArrayList<>();

    ugGroundRooms.add(new Classroom(
        34, 4, 4, 1, 2, 2, 40,
        "UG Ground Classroom 1", "White Board", false
    ));

    ugGroundRooms.add(new Classroom(
        35, 4, 4, 1, 2, 2, 40,
        "UG Ground Classroom 2", "White Board", false
    ));

    ugFloors.add(new Floor(0, ugGroundRooms));


    // UG First Floor (Existing rooms preserved)
    Classroom c1 = new Classroom(
        101, 1, 6, 1, 5, 2, 60,
        "B.tech(CSE)", "Smart Board", true
    );

    Classroom c2 = new Classroom(
        102, 6, 6, 1, 5, 2, 60,
        "B.tech(CSE FYE)", "Smart Board", true
    );

    Classroom c3 = new Classroom(
        103, 6, 6, 1, 5, 2, 60,
        "B.tech(CSE SYE)", "Smart Board", true
    );

    Classroom c4 = new Classroom(
        104, 6, 6, 1, 5, 2, 60,
        "B.Tech CSE TYE", "Smart Board", true
    );

    ArrayList<Computer> computers = new ArrayList<>();
    computers.add(new Computer(1, 16, 512, "i5 intel"));
    computers.add(new Computer(2, 16, 512, "i5 intel"));
    computers.add(new Computer(3, 16, 512, "i5 intel"));
    computers.add(new Computer(4, 16, 512, "i5 intel"));

    Lab lab1 = new Lab(
        106, 4, 4, 1, 2, 2,
        "DSA", 25, computers
    );

    ArrayList<Room> ugFirstRooms = new ArrayList<>();
    ugFirstRooms.add(c1);
    ugFirstRooms.add(c2);
    ugFirstRooms.add(c3);
    ugFirstRooms.add(c4);
    ugFirstRooms.add(lab1);

    ugFloors.add(new Floor(1, ugFirstRooms));


    // UG Second Floor (Sample rooms)
    ArrayList<Room> ugSecondRooms = new ArrayList<>();

    ugSecondRooms.add(new Classroom(
        223, 4, 4, 1, 2, 2, 40,
        "UG Second Floor Classroom 1", "White Board", false
    ));

    ugFloors.add(new Floor(2, ugSecondRooms));

    Building ugBuilding = new Building(
        "Under Graduation (UG Building)", ugFloors
    );


    // ================= PG BUILDING =================

    ArrayList<Floor> pgFloors = new ArrayList<>();

    // PG Ground Floor
    ArrayList<Room> pgGroundRooms = new ArrayList<>();

    pgGroundRooms.add(new Classroom(
        234, 4, 4, 1, 2, 2, 40,
        "PG Ground Classroom 1", "White Board", false
    ));

    pgFloors.add(new Floor(0, pgGroundRooms));


    // PG First Floor
    ArrayList<Room> pgFirstRooms = new ArrayList<>();

    pgFirstRooms.add(new Classroom(
        323, 4, 4, 1, 2, 2, 40,
        "PG First Floor Classroom 1", "White Board", false
    ));

    pgFloors.add(new Floor(1, pgFirstRooms));


    // PG Second Floor
    ArrayList<Room> pgSecondRooms = new ArrayList<>();

    pgSecondRooms.add(new Classroom(
        423, 4, 4, 1, 2, 2, 40,
        "PG Second Floor Classroom 1", "White Board", false
    ));

    pgFloors.add(new Floor(2, pgSecondRooms));

    Building pgBuilding = new Building(
        "Post Graduation (PG Building)", pgFloors
    );


    // ================= MCA BUILDING =================

    ArrayList<Floor> mcaFloors = new ArrayList<>();

    // MCA Ground Floor
    ArrayList<Room> mcaGroundRooms = new ArrayList<>();

    mcaGroundRooms.add(new Classroom(
        534, 4, 4, 1, 2, 2, 40,
        "MCA Ground Classroom 1", "White Board", false
    ));

    mcaFloors.add(new Floor(0, mcaGroundRooms));


    // MCA First Floor
    ArrayList<Room> mcaFirstRooms = new ArrayList<>();

    mcaFirstRooms.add(new Classroom(
        623, 4, 4, 1, 2, 2, 40,
        "MCA First Floor Classroom 1", "White Board", false
    ));

    mcaFloors.add(new Floor(1, mcaFirstRooms));

    Building mcaBuilding = new Building(
        "MCA Building", mcaFloors
    );


    // ================= CAMPUS =================

    ArrayList<Building> buildings = new ArrayList<>();

    buildings.add(ugBuilding);
    buildings.add(pgBuilding);
    buildings.add(mcaBuilding);

    return new Campus(
        "M S BIDVE ENGINEERING COLLEGE LATUR",
        "Vasvadi, Latur",
        4000,
        3,
        buildings
    );
}


    public static void main(String[] args) {
        Campus campus1 = createCampus();
        campus1.display();
    }
}
