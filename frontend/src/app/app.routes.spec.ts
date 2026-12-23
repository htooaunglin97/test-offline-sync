import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { AuthService } from './core/auth/auth.service';
import { LoginPage } from './features/auth/login-page';
import { RegisterPage } from './features/auth/register-page';
import { HomePage } from './features/home/home-page';
import { NotFoundPage } from './features/not-found/not-found-page';

describe('application routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        { provide: AuthService, useValue: { isAuthenticated: () => false } },
      ],
    });
  });

  it('renders the home page at the root path', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/', HomePage);
    expect(component).toBeInstanceOf(HomePage);
  });

  it('renders the login page at /login for signed-out visitors', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/login', LoginPage);
    expect(component).toBeInstanceOf(LoginPage);
  });

  it('renders the registration page at /register for signed-out visitors', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/register', RegisterPage);
    expect(component).toBeInstanceOf(RegisterPage);
  });

  it('renders the not-found page for unknown paths', async () => {
    const harness = await RouterTestingHarness.create();
    const component = await harness.navigateByUrl('/missing/page', NotFoundPage);
    expect(component).toBeInstanceOf(NotFoundPage);
  });
});
