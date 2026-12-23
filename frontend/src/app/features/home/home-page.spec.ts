import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { HomePage } from './home-page';

describe('HomePage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isAuthenticated: () => false } },
      ],
    }).compileComponents();
  });

  it('presents the product overview and signed-out calls to action', () => {
    const fixture = TestBed.createComponent(HomePage);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('h1')?.textContent).toContain('with or without a connection');
    expect(element.querySelectorAll('.feature-card')).toHaveLength(3);
    expect(element.querySelectorAll('.flow-steps li')).toHaveLength(4);
    expect(element.querySelector('a[href="/login"]')?.textContent).toContain('Sign in');
    expect(element.querySelector('a[href="/register"]')?.textContent).toContain('Create an account');
    expect(element.querySelector('a[href="/app"]')).toBeNull();
  });
});
