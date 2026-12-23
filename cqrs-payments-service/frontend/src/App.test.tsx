import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";
import App from "./App";

describe("CQRS payment console routes", () => {
  it("renders the transaction route", () => {
    render(
      <MemoryRouter initialEntries={["/transactions"]}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByRole("heading", { name: /post a payment transaction/i })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "capture" })).toBeInTheDocument();
  });

  it("renders the query route", () => {
    render(
      <MemoryRouter initialEntries={["/payments"]}>
        <App />
      </MemoryRouter>,
    );

    expect(screen.getByRole("heading", { name: /view projected payments/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /by merchant/i })).toBeInTheDocument();
  });
});
