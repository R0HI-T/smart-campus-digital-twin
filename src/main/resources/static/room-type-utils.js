function getRoomType(room) {
    return room.roomType || (room.type === "Lab" ? "LAB" : "CLASSROOM");
}

function filterRoomsByType(rooms, selectedType) {
    return rooms.filter(room => matchesRoomType(room, selectedType));
}

function matchesRoomType(room, selectedType) {
    return selectedType === "all" || getRoomType(room) === selectedType;
}

function formatRoomType(roomType) {
    return roomType
        .toLowerCase()
        .split("_")
        .map(word => word.charAt(0).toUpperCase() + word.slice(1))
        .join(" ");
}

if (typeof module !== "undefined" && module.exports) {
    module.exports = { filterRoomsByType, formatRoomType, getRoomType, matchesRoomType };
}
