import { formatDuration, formatMoney } from "@lms/api-client";

describe("shared formatting used by the mobile app", () => {
  it("formats prices and durations", () => {
    expect(formatMoney(0)).toBe("Free");
    expect(formatMoney(399_900)).toBe("₹3,999");
    expect(formatDuration(5_400)).toBe("1h 30m");
  });
});
