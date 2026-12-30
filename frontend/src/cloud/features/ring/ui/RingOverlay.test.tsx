import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { Avatar } from "@/components/ui/Avatar";

import { RingWrap } from "./RingOverlay";

describe("the avatar ring", () => {
  it("wears the ring somebody chose", () => {
    render(
      <RingWrap ring="TEAL">
        <Avatar name="Gabriel Dinant" hue="#de3b78" src={null} shape="circle" />
      </RingWrap>,
    );

    expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
      "data-ring",
      "TEAL",
    );
  });

  it("still renders the name initials, ring or no ring", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    expect(screen.getByText("MR")).toBeInTheDocument();
  });

  /**
   * The mark is drawn by whoever draws the ring, so a surface cannot carry one without the other.
   * Sized as a share of the avatar rather than in pixels: the same component draws a size-4 chip
   * and a size-22 hero, and a fixed mark floats off the rim of one and vanishes on the other.
   * Capped, because left to grow the share reaches a lump on the hero rather than a badge.
   */
  it("sets the ring's corner mark into the avatar's rim, in the ring's own colours", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    const mark = screen.getByTestId("ring-mark");
    expect(mark.getAttribute("style")).toContain("--ring-gold-a");
    expect(mark.className).toContain("size-[min(38%,22px)]");
  });

  /**
   * A fixed 2px border eats more than half of the 7.6px disc a 20px avatar gets, leaving an
   * unreadable speck - the library card shipped exactly that. The separator is a container-
   * relative length instead, so it scales with what it separates and the mark survives the
   * smallest face the product draws. Asserted on the declaration rather than on a computed width:
   * jsdom resolves neither container queries nor `cqw`, so a test reading the rendered border
   * would pass whatever the ramp happened to say.
   */
  it("scales the mark's separator with the avatar, so it survives the smallest face", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    expect(screen.getByTestId("ring-mark").className).toContain(
      "border-[clamp(1px,8cqw,2px)]",
    );
  });

  it("says nothing to assistive technology, because a ring is decoration", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    expect(screen.getByTestId("avatar-ring")).toHaveAttribute(
      "aria-hidden",
      "true",
    );
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
  });

  /**
   * The ring is drawn behind the avatar, and an avatar is not reliably opaque: the presenter
   * stack's face is `bg-primary/10`. A filled disc composites straight through it and the whole
   * avatar takes the ring's hue, which is what shipped once. The mask is what keeps it a frame.
   */
  it("paints nothing inside the avatar it rings", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    // Asserted on the style attribute rather than on the parsed CSSOM: the vendor-prefixed
    // half is what older WebKit reads, and reading it back as a DOM property is deprecated.
    const style = screen.getByTestId("ring-halo").getAttribute("style");

    expect(style).toContain("padding: 2px");
    expect(style).toContain("mask-composite: exclude");
    expect(style).toContain("-webkit-mask-composite: xor");
    expect(style).toContain("content-box");
  });

  // Pink is love and violet is the saved bookmark. A ring wearing either would read as a gesture
  // somebody made rather than as a ring somebody wears.
  it("draws the ring in its own catalogue colours rather than the love colour", () => {
    render(
      <RingWrap ring="GOLD">
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    const ring = screen.getByTestId("ring-halo");
    expect(ring.getAttribute("style")).toContain("--ring-gold-a");
    expect(ring.getAttribute("style")).toContain("--ring-gold-b");
    expect(ring.className).not.toContain("bg-primary");
    expect(ring.className).not.toContain("bg-secondary");
  });

  /**
   * The ring is drawn behind the avatar rather than as padding around it, so one component
   * decorates a size-4 chip and a size-22 hero alike. A size class that stopped reaching the
   * avatar would silently reset every ringed avatar in the product to the default size.
   */
  it("passes the caller's size straight through to the avatar it rings", () => {
    const { container } = render(
      <RingWrap ring="GOLD">
        <Avatar
          name="Marta Ruiz"
          hue="#6e3ceb"
          src={null}
          shape="circle"
          className="size-22 text-2xl"
        />
      </RingWrap>,
    );

    expect(container.querySelector(".size-22")).not.toBeNull();
  });

  it("renders the avatar untouched where no ring is known", () => {
    const { container } = render(
      <RingWrap ring={null}>
        <Avatar name="Marta Ruiz" hue="#6e3ceb" src={null} shape="circle" />
      </RingWrap>,
    );

    expect(screen.queryByTestId("avatar-ring")).not.toBeInTheDocument();
    expect(container.firstElementChild).toHaveTextContent("MR");
  });
});
