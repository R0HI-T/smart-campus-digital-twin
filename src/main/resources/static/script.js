
// SmartCampus ERP - Room Management

let allRooms = [];

const TEACHING_BOARDS = ["Black Board", "White Board", "Smart Board"];

function escapeHtml(value) {
    return String(value ?? "")
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function floorName(floor) {
    const floorNumber = Number(floor);

    if (floorNumber === 0) {
        return "Ground Floor";
    }
    if (floorNumber === 1) {
        return "First Floor";
    }
    if (floorNumber === 2) {
        return "Second Floor";
    }
    return "Floor " + floorNumber;
}

function hasOption(select, value) {
    return Array.from(select.options).some(option => option.value === value);
}

function wholeNumber(value) {
    return Number.isInteger(value);
}

function classroomFieldErrors(data, requireRoomNo) {
    const errors = [];

    if (requireRoomNo && (!wholeNumber(data.roomNo) || data.roomNo < 1)) {
        errors.push("Room number must be 1 or greater");
    }
    if (!wholeNumber(data.lights) || data.lights <= 0) {
        errors.push("Lights must be greater than 0");
    }
    if (!wholeNumber(data.fans) || data.fans < 1 || data.fans > 9) {
        errors.push("Fans must be between 1 and 9");
    }
    if (!wholeNumber(data.doors) || data.doors < 0) {
        errors.push("Doors must be zero or greater");
    }
    if (!wholeNumber(data.windows) || data.windows < 0) {
        errors.push("Windows must be zero or greater");
    }
    if (!wholeNumber(data.cctvs) || data.cctvs < 1 || data.cctvs > 7) {
        errors.push("CCTV must be between 1 and 7");
    }
    if (!wholeNumber(data.capacity) || data.capacity < 1 || data.capacity > 100) {
        errors.push("Capacity must be between 1 and 100");
    }
    if (!data.className) {
        errors.push("Class name is required");
    } else if (data.className.length > 50) {
        errors.push("Class name must be at most 50 characters");
    }
    if (!TEACHING_BOARDS.includes(data.teachingBoard)) {
        errors.push("Teaching board must be Black Board, White Board, or Smart Board");
    }
    if (typeof data.projector !== "boolean") {
        errors.push("Projector is required");
    }

    return errors;
}

function showFormError(element, messages) {
    const text = Array.isArray(messages)
        ? messages.filter(Boolean).join("\n")
        : String(messages || "Request failed");

    element.textContent = text;
    element.hidden = text.length === 0;
}

function clearFormError(element) {
    element.textContent = "";
    element.hidden = true;
}

async function readResponseBody(response) {
    const text = await response.text();

    if (!text) {
        return {};
    }

    try {
        return JSON.parse(text);
    } catch (error) {
        return { message: text };
    }
}

function responseErrorText(body) {
    if (body && body.errors && typeof body.errors === "object") {
        const messages = Object.values(body.errors).filter(Boolean);
        if (messages.length > 0) {
            return messages.join("\n");
        }
    }
    if (body && body.message) {
        return body.message;
    }
    return "Request failed. Please check the entered values.";
}

// Load room records from Spring Boot backend
async function loadRooms() {

    const tableBody = document.getElementById("roomsTableBody");
    const searchInput = document.getElementById("searchInput");
    const typeFilter = document.getElementById("roomTypeFilter");
    const buildingFilter = document.getElementById("buildingFilter");
    const floorFilter = document.getElementById("floorFilter");
    const previousSearch = searchInput.value;
    const previousType = typeFilter.value;
    const previousBuilding = buildingFilter.value;
    const previousFloor = floorFilter.value;

    try {

        const response = await fetch("/api/rooms");

        if (!response.ok) {
            throw new Error("Unable to fetch room records");
        }

        allRooms = await response.json();

        updateSummary();
        populateBuildingFilter();

        if (hasOption(buildingFilter, previousBuilding)) {
            buildingFilter.value = previousBuilding;
        }

        populateFloorFilter();

        if (hasOption(floorFilter, previousFloor)) {
            floorFilter.value = previousFloor;
        }

        searchInput.value = previousSearch;
        typeFilter.value = previousType;
        filterRooms();

    } catch (error) {

        console.error("Error:", error);

        tableBody.innerHTML = `
            <tr>
                <td colspan="9" class="loading-message">
                    Unable to load campus records. Please check the server.
                </td>
            </tr>
        `;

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

    buildingFilter.innerHTML =
        '<option value="all">All buildings</option>';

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

    floorFilter.innerHTML =
        '<option value="all">All floors</option>';

    floors.forEach(floor => {

        const option = document.createElement("option");

        option.value = floor;

        option.textContent = floorName(floor);

        floorFilter.appendChild(option);
    });
}


// Display rooms in the table
function displayRooms(rooms) {

    const tableBody =
        document.getElementById("roomsTableBody");

    const recordCount =
        document.getElementById("recordCount");

    tableBody.innerHTML = "";

    recordCount.textContent =
        `${rooms.length} records found`;

    if (rooms.length === 0) {

        tableBody.innerHTML = `
            <tr>
                <td colspan="9" class="loading-message">
                    No matching rooms found.
                </td>
            </tr>
        `;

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

        const roomNo = Number(room.roomNo);

        row.innerHTML = `
            <td><strong>${escapeHtml(roomNo)}</strong></td>
            <td>${escapeHtml(room.type)}: ${escapeHtml(name)}</td>
            <td>${escapeHtml(room.building)}</td>
            <td>${escapeHtml(floorName(room.floorNo))}</td>
            <td>${escapeHtml(room.capacity)}</td>
            <td>${escapeHtml(room.lights)}</td>
            <td>${escapeHtml(room.fans)}</td>
            <td>${escapeHtml(projector)}</td>
            <td>
    <button class="edit-button" onclick="editRoom(${roomNo})">
        Edit
    </button>

    <button class="delete-button" onclick="deleteRoom(${roomNo})">
        Delete
    </button>
</td>
        `;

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

        const matchesType =
            selectedType === "all" ||
            room.type === selectedType;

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
const roomFormError = document.getElementById("roomFormError");

function openRoomModal() {
    clearFormError(roomFormError);
    roomModal.classList.add("show");
}

function closeRoomModal() {
    roomModal.classList.remove("show");
    roomForm.reset();
    clearFormError(roomFormError);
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
    const fieldErrors = classroomFieldErrors(roomData, true);

    clearFormError(roomFormError);

    if (fieldErrors.length > 0) {
        showFormError(roomFormError, fieldErrors);
        return;
    }

    if (allRooms.some(room => room.roomNo === roomData.roomNo)) {
        showFormError(roomFormError,
            "Room number " + roomData.roomNo + " already exists");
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

        const body = await readResponseBody(response);

        if (!response.ok) {
            showFormError(roomFormError, responseErrorText(body));
            return;
        }

        alert(body.message || "Classroom added successfully");

        closeRoomModal();

        // Refresh records from backend
        await loadRooms();

    } catch (error) {

        console.error(error);
        showFormError(roomFormError,
            "Unable to save classroom. Please check the server.");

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

        const body = await readResponseBody(response);

        if (!response.ok) {
            alert(responseErrorText(body));
            return;
        }

        alert(body.message || "Room deleted successfully");

        await loadRooms();

    } catch (error) {
        console.error(error);
        alert("Unable to delete room. Please check the server.");
    }
}


// EDIT CLASSROOM FUNCTIONALITY

const editRoomModal = document.getElementById("editRoomModal");
const editRoomForm = document.getElementById("editRoomForm");
const editRoomFormError = document.getElementById("editRoomFormError");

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
    editRoomForm.elements["capacity"].value = room.capacity;
    editRoomForm.elements["className"].value = room.className;
    editRoomForm.elements["teachingBoard"].value = room.teachingBoard;
    editRoomForm.elements["lights"].value = room.lights;
    editRoomForm.elements["fans"].value = room.fans;
    editRoomForm.elements["doors"].value = room.doors;
    editRoomForm.elements["windows"].value = room.windows;
    editRoomForm.elements["cctvs"].value = room.cctvs;
    editRoomForm.elements["projector"].value = String(room.projector);

    clearFormError(editRoomFormError);
    editRoomModal.classList.add("show");
}

// Close modal
function closeEditRoomModal() {
    editRoomModal.classList.remove("show");
    editRoomForm.reset();
    clearFormError(editRoomFormError);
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

    const updatedData = {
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
    const fieldErrors = classroomFieldErrors(updatedData, false);

    clearFormError(editRoomFormError);

    if (fieldErrors.length > 0) {
        showFormError(editRoomFormError, fieldErrors);
        return;
    }

    updateButton.disabled = true;
    updateButton.textContent = "Updating...";

    try {

        const response = await fetch(`/api/rooms/${roomNo}`, {
            method: "PUT",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(updatedData)
        });

        const body = await readResponseBody(response);

        if (!response.ok) {
            showFormError(editRoomFormError, responseErrorText(body));
            return;
        }

        alert(body.message || "Classroom updated successfully");

        closeEditRoomModal();

        await loadRooms();

    } catch (error) {

        console.error(error);
        showFormError(editRoomFormError,
            "Unable to update classroom. Please check the server.");

    } finally {

        updateButton.disabled = false;
        updateButton.textContent = "Save Changes";
    }
});
