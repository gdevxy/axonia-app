import * as THREE from "three";

/**
 * The rings of an echo cross the page behind the bands too, where they would say something is held there. So the bands
 * stamp the stencil, and a ring is drawn only where they did.
 */
const GROUND = 1;

/** Drawn before anything that stands on it, so the stamp is down by the time they test for it. */
const GROUND_FIRST = -1;

type Drawn = THREE.Object3D & { material: THREE.Material | THREE.Material[] };

function materialsOf(object: Drawn): THREE.Material[] {
  return Array.isArray(object.material) ? object.material : [object.material];
}

export function stampGround(objects: readonly Drawn[]): void {
  for (const object of objects) {
    object.renderOrder = GROUND_FIRST;
    for (const material of materialsOf(object)) {
      material.stencilWrite = true;
      material.stencilRef = GROUND;
      material.stencilFunc = THREE.AlwaysStencilFunc;
      material.stencilZPass = THREE.ReplaceStencilOp;
    }
  }
}

export function standOnGround(objects: readonly Drawn[]): void {
  for (const object of objects) {
    for (const material of materialsOf(object)) {
      material.stencilWrite = true;
      material.stencilRef = GROUND;
      material.stencilFunc = THREE.EqualStencilFunc;
      material.stencilZPass = THREE.KeepStencilOp;
    }
  }
}
