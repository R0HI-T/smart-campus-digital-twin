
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
        this.door = door;
        this.window = window;
        setCctvs(cctv);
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
        if (lights > 0) {
            this.lights = lights;
        } else {
            System.out.println("Enter valid lights for room " + roomNo);
        }
    }

    public void setFans(int fans) {
        if (fans > 0 && fans < 10) {
            this.fans = fans;
        } else {
            System.out.println("Enter valid fans");
        }
    }

    public void setCctvs(int cctv) {
        if (cctv > 0 && cctv < 8) {
            this.cctv = cctv;
        } else {
            System.out.println("Enter valid CCTV");
        }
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

    public void setCapacityOfStudents(int capacity) {
    if (capacity > 0 && capacity <= 100) {
        this.capacityOfStudents = capacity;
    } else {
        System.out.println("Enter capacity between 1 and 100");
    }
}

    public void setClassNames(String className) {
    if (className != null &&
        !className.trim().isEmpty() &&
        className.length() <= 50) {

        this.className = className;
    } else {
        System.out.println("Enter valid class name");
    }
}

    public void setTeachingBoards(String teachingBoard) {
        if (teachingBoard != null &&
            (teachingBoard.equalsIgnoreCase("black Board") ||
             teachingBoard.equalsIgnoreCase("white Board") ||
             teachingBoard.equalsIgnoreCase("smart Board"))) {

            this.teachingBoard = teachingBoard;
        } else {
            System.out.println("Enter valid teaching board");
        }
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
