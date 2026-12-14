
// SmartCampus ERP - Room Management

let allRooms = [];

function showRoomMessage(tableBody, message) {
    const row = document.createElement("tr");
    const cell = document.createElement("td");
    cell.colSpan = 9;
    cell.className = "loading-message";
    cell.textContent = message;
    row.appendChild(cell);
    tableBody.appendChild(row);
}

function appendTextCell(row, value) {
    const cell = document.createElement("td");
    cell.textContent = value == null ? "" : String(value);
    row.appendChild(cell);
    return cell;
}

// Load room records from Spring Boot backend
async function loadRooms() {

    const tableBody = document.getElementById("roomsTableBody");

    try {

        const response = await fetch("/api/rooms");

        if (!response.ok) {
            throw new Error("Unable to fetch room records");
        }

        allRooms = await response.json();

        updateSummary();
populateBuildingFilter();
populateFloorFilter();
displayRooms(allRooms);

    } catch (error) {

        console.error("Error:", error);

        tableBody.replaceChildren();
        showRoomMessage(tableBody, "Unable to load campus records. Please check the server.");

        document.getElementById("recordCount").textContent =
            "Unable to load records";
    }
}


// Calculate dashboard summary
function updateSummary() {

    const totalRooms = allRooms.length;

    const classrooms = allRooms.filter(
        room => room.type === "Classroom"
    );

    const labs = allRooms.filter(
        room => room.type === "Lab"
    );

    const totalCapacity = allRooms.reduce(
        (total, room) => total + Number(room.capacity || 0),
        0
    );

    document.getElementById("totalRooms").textContent =
        totalRooms;

    document.getElementById("totalClassrooms").textContent =
        classrooms.length;

    document.getElementById("totalLabs").textContent =
        labs.length;

    document.getElementById("totalCapacity").textContent =
        totalCapacity;
}


// Populate building dropdown
function populateBuildingFilter() {

    const buildingFilter =
        document.getElementById("buildingFilter");

    const buildings = [
        ...new Set(allRooms.map(room => room.building))
    ];

    buildingFilter.replaceChildren();

    const allBuildingsOption = document.createElement("option");
    allBuildingsOption.value = "all";
    allBuildingsOption.textContent = "All buildings";
    buildingFilter.appendChild(allBuildingsOption);

    buildings.forEach(building => {

        const option = document.createElement("option");

        option.value = building;
        option.textContent = building;

        buildingFilter.appendChild(option);
    });
}


// Populate floor dropdown based on selected building
function populateFloorFilter() {

    const buildingFilter =
        document.getElementById("buildingFilter");

    const floorFilter =
        document.getElementById("floorFilter");

    const selectedBuilding = buildingFilter.value;

    const filteredRooms = allRooms.filter(room =>
        selectedBuilding === "all" ||
        room.building === selectedBuilding
    );

    const floors = [
        ...new Set(filteredRooms.map(room => room.floorNo))
    ].sort((a, b) => a - b);

    floorFilter.replaceChildren();

    const allFloorsOption = document.createElement("option");
    allFloorsOption.value = "all";
    allFloorsOption.textContent = "All floors";
    floorFilter.appendChild(allFloorsOption);

    floors.forEach(floor => {

        const option = document.createElement("option");

        option.value = floor;

        const floorName = floor === 0
            ? "Ground Floor"
            : floor === 1
                ? "First Floor"
                : floor === 2
                    ? "Second Floor"
                    : `Floor ${floor}`;

        option.textContent = floorName;

        floorFilter.appendChild(option);
    });
}


// Display rooms in the table
function displayRooms(rooms) {

    const tableBody =
        document.getElementById("roomsTableBody");

    const recordCount =
        document.getElementById("recordCount");

    tableBody.replaceChildren();

    recordCount.textContent =
        `${rooms.length} records found`;

    if (rooms.length === 0) {

        showRoomMessage(tableBody, "No matching rooms found.");
        return;
    }

    rooms.forEach(room => {

        const name = room.type === "Lab"
            ? room.labName
            : room.className;

        const projector = room.type === "Classroom"
            ? (room.projector ? "Yes" : "No")
            : "—";

        const row = document.createElement("tr");

        const roomNumberCell = document.createElement("td");
        const roomNumber = document.createElement("strong");
        roomNumber.textContent = String(room.roomNo);
        roomNumberCell.appendChild(roomNumber);
        row.appendChild(roomNumberCell);

        appendTextCell(
            row,
            `${formatRoomType(getRoomType(room))} (${room.type}): ${name ?? ""}`);
        appendTextCell(row, room.building);
        appendTextCell(row, room.floorNo);
        appendTextCell(row, room.capacity);
        appendTextCell(row, room.lights);
        appendTextCell(row, room.fans);
        appendTextCell(row, projector);

        const actionsCell = document.createElement("td");
        const editButton = document.createElement("button");
        editButton.type = "button";
        editButton.className = "edit-button";
        editButton.textContent = "Edit";
        editButton.addEventListener("click", () => editRoom(room.roomNo));

        const deleteButton = document.createElement("button");
        deleteButton.type = "button";
        deleteButton.className = "delete-button";
        deleteButton.textContent = "Delete";
        deleteButton.addEventListener("click", () => deleteRoom(room.roomNo));

        actionsCell.appendChild(editButton);
        actionsCell.appendChild(deleteButton);
        row.appendChild(actionsCell);

        tableBody.appendChild(row);
    });
}


// Search and filter rooms
function filterRooms() {

    const searchText =
        document.getElementById("searchInput")
            .value.toLowerCase();

    const selectedType =
        document.getElementById("roomTypeFilter").value;

    const selectedBuilding =
        document.getElementById("buildingFilter").value;

    const selectedFloor =
        document.getElementById("floorFilter").value;

    const filteredRooms = allRooms.filter(room => {

        const name = room.type === "Lab"
            ? room.labName
            : room.className;

        const matchesSearch =
            String(room.roomNo).includes(searchText) ||
            String(name || "").toLowerCase().includes(searchText);

        const matchesType = matchesRoomType(room, selectedType);

        const matchesBuilding =
            selectedBuilding === "all" ||
            room.building === selectedBuilding;

        const matchesFloor =
            selectedFloor === "all" ||
            String(room.floorNo) === selectedFloor;

        return matchesSearch &&
            matchesType &&
            matchesBuilding &&
            matchesFloor;
    });

    displayRooms(filteredRooms);
}


// Connect search and filter controls
document.getElementById("searchInput")
    .addEventListener("input", filterRooms);

document.getElementById("roomTypeFilter")
    .addEventListener("change", filterRooms);

document.getElementById("buildingFilter")
    .addEventListener("change", function() {

        populateFloorFilter();
        filterRooms();

    });

document.getElementById("floorFilter")
    .addEventListener("change", filterRooms);


// Load data when page opens
loadRooms();

// Add Classroom functionality

const roomModal = document.getElementById("roomModal");
const roomForm = document.getElementById("roomForm");

function openRoomModal() {
    roomModal.classList.add("show");
}

function closeRoomModal() {
    roomModal.classList.remove("show");
    roomForm.reset();
}

document.getElementById("addRoomButton")
    .addEventListener("click", openRoomModal);

document.getElementById("closeModal")
    .addEventListener("click", closeRoomModal);

document.getElementById("cancelModal")
    .addEventListener("click", closeRoomModal);


// Submit classroom data to Spring Boot
roomForm.addEventListener("submit", async function (event) {

    event.preventDefault();

    const formData = new FormData(roomForm);

    const roomData = {
        roomNo: Number(formData.get("roomNo")),
        roomType: formData.get("roomType"),
        capacity: Number(formData.get("capacity")),
        className: formData.get("className").trim(),
        teachingBoard: formData.get("teachingBoard"),
        lights: Number(formData.get("lights")),
        fans: Number(formData.get("fans")),
        doors: Number(formData.get("doors")),
        windows: Number(formData.get("windows")),
        cctvs: Number(formData.get("cctvs")),
        projector: formData.get("projector") === "true"
    };

    const saveButton = document.getElementById("saveRoomButton");

    // Basic duplicate room check
    if (allRooms.some(room => room.roomNo === roomData.roomNo)) {
        alert("This room number already exists.");
        return;
    }

    saveButton.disabled = true;
    saveButton.textContent = "Saving...";

    try {

        const response = await fetch("/api/rooms", {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(roomData)
        });

        if (!response.ok) {
            throw new Error("Failed to save classroom");
        }

        const message = await response.text();

        alert(message);

        closeRoomModal();

        // Refresh records from backend
        await loadRooms();

    } catch (error) {

        console.error(error);
        alert("Unable to save classroom. Please check the server.");

    } finally {

        saveButton.disabled = false;
        saveButton.textContent = "Save Classroom";
    }

});

async function deleteRoom(roomNo) {

    const confirmed = confirm(
        `Are you sure you want to delete room ${roomNo}?`
    );

    if (!confirmed) {
        return;
    }

    try {
        const response = await fetch(`/api/rooms/${roomNo}`, {
            method: "DELETE"
        });

        if (!response.ok) {
            throw new Error("Failed to delete room");
        }

        const message = await response.text();

        alert(message);

        await loadRooms();

    } catch (error) {
        console.error(error);
        alert("Unable to delete room. Please check the server.");
    }
}


// EDIT CLASSROOM FUNCTIONALITY

const editRoomModal = document.getElementById("editRoomModal");
const editRoomForm = document.getElementById("editRoomForm");

// Open modal and load existing room details
function editRoom(roomNo) {

    const room = allRooms.find(r => r.roomNo === roomNo);

    if (!room) {
        alert("Room not found!");
        return;
    }

    if (room.type !== "Classroom") {
        alert("Only classrooms can be edited!");
        return;
    }

    editRoomForm.elements["roomNo"].value = room.roomNo;
    editRoomForm.elements["originalRoomNo"].value = room.roomNo;
    editRoomForm.elements["roomType"].value = getRoomType(room);
    editRoomForm.elements["capacity"].value = room.capacity;
    editRoomForm.elements["className"].value = room.className;
    editRoomForm.elements["teachingBoard"].value = room.teachingBoard;
    editRoomForm.elements["lights"].value = room.lights;
    editRoomForm.elements["fans"].value = room.fans;
    editRoomForm.elements["doors"].value = room.doors;
    editRoomForm.elements["windows"].value = room.windows;
    editRoomForm.elements["cctvs"].value = room.cctvs;
    editRoomForm.elements["projector"].value = String(room.projector);

    editRoomModal.classList.add("show");
}

// Close modal
function closeEditRoomModal() {
    editRoomModal.classList.remove("show");
    editRoomForm.reset();
}

document.getElementById("closeEditModal")
    .addEventListener("click", closeEditRoomModal);

document.getElementById("cancelEditModal")
    .addEventListener("click", closeEditRoomModal);


// Submit updated classroom details
editRoomForm.addEventListener("submit", async function (event) {

    event.preventDefault();

    const formData = new FormData(editRoomForm);

    const roomNo = Number(formData.get("roomNo"));
    const originalRoomNo = Number(formData.get("originalRoomNo"));

    const updatedData = {
        roomNo,
        roomType: formData.get("roomType"),
        lights: Number(formData.get("lights")),
        fans: Number(formData.get("fans")),
        doors: Number(formData.get("doors")),
        windows: Number(formData.get("windows")),
        cctvs: Number(formData.get("cctvs")),
        capacity: Number(formData.get("capacity")),
        className: formData.get("className").trim(),
        teachingBoard: formData.get("teachingBoard"),
        projector: formData.get("projector") === "true"
    };

    const updateButton = document.getElementById("updateRoomButton");

    updateButton.disabled = true;
    updateButton.textContent = "Updating...";

    try {

        const response = await fetch(`/api/rooms/${originalRoomNo}`, {
            method: "PUT",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(updatedData)
        });

        if (!response.ok) {
            let message = "Unable to update classroom. Please check the server.";
            try {
                const errorResponse = await response.json();
                if (errorResponse.message) {
                    message = errorResponse.message;
                }
            } catch (error) {
                console.error("Could not read the update error response", error);
            }
            throw new Error(message);
        }

        const message = await response.text();

        alert(message);

        closeEditRoomModal();

        await loadRooms();

    } catch (error) {

        console.error(error);
        alert(error.message);

    } finally {

        updateButton.disabled = false;
        updateButton.textContent = "Save Changes";
    }
});
