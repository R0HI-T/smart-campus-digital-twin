const assert = require("node:assert/strict");
const test = require("node:test");
const { filterRoomsByType, getRoomType, matchesRoomType } =
    require("../../main/resources/static/room-type-utils.js");

test("filters rooms by their selected room category", () => {
    const rooms = [
        { roomNo: 101, type: "Classroom", roomType: "CLASSROOM" },
        { roomNo: 106, type: "Lab", roomType: "LAB" },
        { roomNo: 201, type: "Classroom", roomType: "LIBRARY" }
    ];

    assert.deepEqual(
        filterRoomsByType(rooms, "LIBRARY").map(room => room.roomNo),
        [201]
    );
    assert.equal(filterRoomsByType(rooms, "all").length, 3);
    assert.equal(matchesRoomType(rooms[1], "LAB"), true);
    assert.equal(matchesRoomType(rooms[1], "CLASSROOM"), false);
});

test("uses physical room subtype when reading legacy room records", () => {
    assert.equal(getRoomType({ type: "Classroom" }), "CLASSROOM");
    assert.equal(getRoomType({ type: "Lab" }), "LAB");
});
