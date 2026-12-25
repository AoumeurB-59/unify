import { render } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { pathForRoute, routeFromPath } from '@/routing';
import ShowcaseDisabled from './ShowcaseDisabled';

describe('routage de la vitrine interne', () => {
  it('reconnaît le chemin de la vitrine sans être lié depuis la navigation', () => {
    expect(routeFromPath('/design-system')).toEqual({ name: 'showcase' });
    expect(routeFromPath('/design-system/')).toEqual({ name: 'showcase' });
    expect(pathForRoute({ name: 'showcase' })).toBe('/design-system');
  });

  it('fournit un composant inerte lorsque la vitrine est désactivée', () => {
    const { container } = render(<ShowcaseDisabled />);
    expect(container).toBeEmptyDOMElement();
  });
}, 30_000);
