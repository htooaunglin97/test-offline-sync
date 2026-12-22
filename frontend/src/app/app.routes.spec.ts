import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { HomePage } from './features/home/home-page';
import { NotFoundPage } from './features/not-found/not-found-page';

describe('application routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes)],
    });
  });

  it('renders the home page at the root path', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/', HomePage);
    expect(component).toBeInstanceOf(HomePage);
  });

  it('renders the not-found page for unknown paths', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/missing/page', NotFoundPage);
    expect(component).toBeInstanceOf(NotFoundPage);
  });
});
